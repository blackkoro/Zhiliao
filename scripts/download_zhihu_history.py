#!/usr/bin/env python3
"""Download historical Zhihu APKs from Wandoujia and build DEX-only test APKs."""

from __future__ import annotations

import argparse
import hashlib
import html
import json
import re
import subprocess
import sys
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

HISTORY_URL = "https://www.wandoujia.com/apps/584215/history"
USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/131.0.0.0 Safari/537.36"
)

ENTRY_RE = re.compile(
    r'data-app-vcode="(?P<vcode>\d+)"\s+data-app-vname="(?P<vname>[^"]+)"'
    r'[^>]*?href="(?P<href>https://www\.wandoujia\.com/apps/584215/history_v\d+)"',
    re.S,
)
DL_BTN_RE = re.compile(
    r'<a[^>]*class="[^"]*normal-dl-btn[^"]*"[^>]*data-href="(?P<url>[^"]+)"',
    re.I | re.S,
)


def fetch_text(url: str, timeout: int = 20) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read().decode("utf-8", errors="ignore")


def collect_test_versions(test_dir: Path) -> list[tuple[str, str]]:
    seen: dict[tuple[str, str], None] = {}
    for apk in sorted(test_dir.glob("*.apk")):
        stem = apk.stem
        if " " not in stem:
            continue
        vname, vcode = stem.rsplit(" ", 1)
        if vcode.isdigit():
            seen[(vname, vcode)] = None

    baseline_file = test_dir / "baseline.json"
    if baseline_file.exists():
        data = json.loads(baseline_file.read_text(encoding="utf-8"))
        for key in data.keys():
            if " " in key:
                vname, vcode = key.rsplit(" ", 1)
                if vcode.isdigit():
                    seen[(vname, vcode)] = None

    return sorted(seen.keys(), key=lambda x: int(x[1]))


def parse_history_entries(page_html: str) -> dict[tuple[str, str], str]:
    entries: dict[tuple[str, str], str] = {}
    for m in ENTRY_RE.finditer(page_html):
        entries[(m.group("vname"), m.group("vcode"))] = m.group("href")
    return entries


def extract_download_url(detail_html: str) -> str | None:
    m = DL_BTN_RE.search(detail_html)
    if not m:
        return None
    return html.unescape(m.group("url"))


def download_file(url: str, dest: Path, timeout: int = 60) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = dest.with_suffix(dest.suffix + ".part")

    parsed = urllib.parse.urlparse(url)
    qs = urllib.parse.parse_qs(parsed.query)
    expected_md5 = qs.get("md5", [None])[0]

    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Referer": HISTORY_URL})
    md5_hash = hashlib.md5()
    downloaded = 0

    with urllib.request.urlopen(req, timeout=timeout) as resp, tmp_path.open("wb") as f:
        total = int(resp.headers.get("Content-Length") or 0)
        while True:
            chunk = resp.read(1024 * 256)
            if not chunk:
                break
            f.write(chunk)
            md5_hash.update(chunk)
            downloaded += len(chunk)
            if total > 0:
                pct = downloaded * 100 / total
                print(f"\r  {downloaded / (1024 * 1024):.1f}/{total / (1024 * 1024):.1f} MB ({pct:.1f}%)", end="", flush=True)
    print()

    if expected_md5 and md5_hash.hexdigest().lower() != expected_md5.lower():
        tmp_path.unlink(missing_ok=True)
        raise ValueError(f"MD5 mismatch: expected {expected_md5}, got {md5_hash.hexdigest()}")

    tmp_path.replace(dest)


def strip_apk_to_dex(src_apk: Path, dst_apk: Path) -> int:
    dst_apk.parent.mkdir(parents=True, exist_ok=True)
    tmp_dst = dst_apk.with_suffix(".apk.part")
    dex_count = 0
    with zipfile.ZipFile(src_apk, "r") as zin, zipfile.ZipFile(tmp_dst, "w", compression=zipfile.ZIP_DEFLATED) as zout:
        for info in zin.infolist():
            if re.fullmatch(r"classes\d*\.dex", info.filename):
                zout.writestr(info.filename, zin.read(info.filename))
                dex_count += 1
    if dex_count == 0:
        tmp_dst.unlink(missing_ok=True)
        raise ValueError(f"No classes*.dex found in {src_apk}")
    tmp_dst.replace(dst_apk)
    return dex_count


def detect_apk_version(apk_path: Path) -> tuple[str, str] | None:
    import os
    sdk_root = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    if sdk_root:
        build_tools = Path(sdk_root) / "build-tools"
        if build_tools.exists():
            for aapt2 in sorted(build_tools.glob("*/aapt2*"), reverse=True):
                try:
                    out = subprocess.check_output([str(aapt2), "dump", "badging", str(apk_path)], text=True, stderr=subprocess.DEVNULL)
                    m = re.search(r"versionCode='(\d+)'.*?versionName='([^']+)'", out)
                    if m:
                        return m.group(2), m.group(1)
                except Exception:
                    pass
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description="Download historical Zhihu APKs and build DEX-only test APKs.")
    parser.add_argument("--test-dir", type=Path, default=Path("app/test"), help="Directory containing '<versionName> <versionCode>.apk' and baseline.json")
    parser.add_argument("--out-dir", type=Path, default=Path("apks"), help="Output directory for downloaded full APKs")
    parser.add_argument("--dry-run", action="store_true", help="Only resolve and print download URLs without downloading")
    parser.add_argument("--build-test-apks", action="store_true", help="Strip downloaded APKs in --out-dir to DEX-only APKs in --test-dir")
    parser.add_argument("--strip-apk", type=Path, help="Strip a single local APK into --test-dir/<versionName> <versionCode>.apk")
    parser.add_argument("--version-name", help="Override versionName for --strip-apk")
    parser.add_argument("--version-code", help="Override versionCode for --strip-apk")
    args = parser.parse_args()

    if args.strip_apk:
        vname, vcode = args.version_name, args.version_code
        if not (vname and vcode):
            detected = detect_apk_version(args.strip_apk)
            if not detected:
                print("Failed to detect versionName/versionCode; pass --version-name and --version-code", file=sys.stderr)
                return 1
            vname = vname or detected[0]
            vcode = vcode or detected[1]
        dst = args.test_dir / f"{vname} {vcode}.apk"
        count = strip_apk_to_dex(args.strip_apk, dst)
        print(f"[STRIP] {args.strip_apk} -> {dst} ({count} dexes, {dst.stat().st_size / (1024 * 1024):.2f} MB)")
        return 0

    targets = collect_test_versions(args.test_dir)
    if not targets:
        print(f"No test APKs or baseline.json entries found in {args.test_dir}", file=sys.stderr)
        return 1

    print(f"Fetching {HISTORY_URL} ...")
    entries = parse_history_entries(fetch_text(HISTORY_URL))
    by_vname = {vname: (vcode, href) for (vname, vcode), href in entries.items()}

    missing: list[str] = []
    for vname, vcode in targets:
        detail_url = entries.get((vname, vcode))
        if not detail_url and vname in by_vname:
            found_vcode, detail_url = by_vname[vname]
            print(f"[WARN] {vname}: versionCode {vcode} not matched, using {found_vcode}")
            vcode = found_vcode
        if not detail_url:
            missing.append(f"{vname} ({vcode})")
            continue

        dest = args.out_dir / f"zhihu_{vname}_{vcode}.apk"
        if dest.exists():
            print(f"[SKIP] {dest} already exists")
        else:
            dl_url = extract_download_url(fetch_text(detail_url))
            if not dl_url:
                print(f"[FAIL] Could not find download URL on {detail_url}", file=sys.stderr)
                continue
            if args.dry_run:
                print(f"[OK] {vname} ({vcode}) -> {dest}\n     {dl_url}")
            else:
                print(f"[DOWN] {vname} ({vcode}) -> {dest}")
                try:
                    download_file(dl_url, dest)
                except Exception as exc:
                    print(f"[FAIL] {vname} ({vcode}): {exc}", file=sys.stderr)
                    continue

        if args.build_test_apks and not args.dry_run and dest.exists():
            test_apk = args.test_dir / f"{vname} {vcode}.apk"
            if test_apk.exists():
                print(f"[SKIP] {test_apk} already exists")
            else:
                count = strip_apk_to_dex(dest, test_apk)
                print(f"[STRIP] {test_apk} ({count} dexes)")

    if missing:
        print("Not found on Wandoujia history page:", ", ".join(missing))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
