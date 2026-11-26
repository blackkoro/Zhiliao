package com.shatyuka.zhiliao;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebViewClient;
import android.widget.SeekBar;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.luckypray.dexkit.DexKitCacheBridge.RecyclableBridge;
import org.luckypray.dexkit.query.enums.MatchType;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.FieldsMatcher;
import org.luckypray.dexkit.query.matchers.InterfacesMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;
import org.luckypray.dexkit.wrap.DexClass;
import org.luckypray.dexkit.wrap.DexMethod;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.luckypray.dexkit.DexKitCacheBridge.Cache;

@RunWith(AndroidJUnit4.class)
public class DexKitBaselineTest {
    public static final MemoryCache SHARED_CACHE = new MemoryCache();

    static final class MemoryCache implements Cache {
        private final ConcurrentHashMap<String, String> strings = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, List<String>> lists = new ConcurrentHashMap<>();

        @Override
        public String getString(String key, String defaultValue) {
            String v = strings.get(key);
            return v != null ? v : defaultValue;
        }

        @Override
        public void putString(String key, String value) {
            strings.put(key, value);
        }

        @Override
        public List<String> getStringList(String key, List<String> defaultValue) {
            List<String> v = lists.get(key);
            return v != null ? v : defaultValue;
        }

        @Override
        public void putStringList(String key, List<String> value) {
            lists.put(key, value);
        }

        @Override
        public void remove(String key) {
            strings.remove(key);
            lists.remove(key);
        }

        @Override
        public Collection<String> getAllKeys() {
            List<String> keys = new ArrayList<>(strings.keySet());
            keys.addAll(lists.keySet());
            return keys;
        }

        @Override
        public void clearAll() {
            strings.clear();
            lists.clear();
        }
    }
    private static String readText(File file) throws Exception {
        byte[] buf = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int off = 0;
            while (off < buf.length) {
                int r = fis.read(buf, off, buf.length - off);
                if (r < 0) break;
                off += r;
            }
        }
        return new String(buf, StandardCharsets.UTF_8);
    }

    @Test
    public void verifyAllVersionsAgainstBaseline() throws Exception {
        File dir = new File("/data/local/tmp/zhiliao_test");
        File baselineFile = new File(dir, "baseline.json");
        Assert.assertTrue("baseline.json missing", baselineFile.exists());

        JSONObject baseline = new JSONObject(readText(baselineFile));
        MemoryCache cache = SHARED_CACHE;

        Iterator<String> keys = baseline.keys();
        int count = 0;
        while (keys.hasNext()) {
            String versionKey = keys.next();
            File apk = new File(dir, versionKey + ".apk");
            Assert.assertTrue("Missing test APK: " + apk.getAbsolutePath(), apk.exists());

            JSONObject ver = baseline.getJSONObject(versionKey);
            String vcode = versionKey.substring(versionKey.lastIndexOf(' ') + 1);
            DexKitHelper.initForTest(cache, "zhihu:" + vcode, apk.getAbsolutePath());

            try (RecyclableBridge bridge = DexKitHelper.openBridge()) {
                // 1. Helper.WebViewClientWrapper
                String expectedWebViewClient = ver.getJSONObject("Helper").getString("WebViewClientWrapper");
                DexClass webViewClient = bridge.getClassOrNull("helper_webview_client_wrapper",
                        findClass -> findClass.searchPackages("com.zhihu.android.app.mercury.web")
                                .matcher(new ClassMatcher().superClass(WebViewClient.class.getName())));
                Assert.assertNotNull(versionKey + " WebViewClientWrapper", webViewClient);
                Assert.assertEquals(versionKey + " WebViewClientWrapper", expectedWebViewClient, webViewClient.getClassName());

                // 2. LaunchAd
                JSONObject launchAd = ver.getJSONObject("LaunchAd");
                DexClass adNet = bridge.getClassOrNull("launchad_network_manager",
                        findClass -> findClass.searchPackages("com.zhihu.android.sdk.launchad")
                                .matcher(new ClassMatcher()
                                        .fields(new FieldsMatcher().add(
                                                new FieldMatcher().name("c").type("okhttp3.", StringMatchType.StartsWith)
                                        ))
                                        .methods(new MethodsMatcher().add(
                                                new MethodMatcher().name("a")
                                                        .paramTypes(int.class, long.class, long.class, String.class)
                                                        .returnType(String.class)
                                        ))));
                Assert.assertNotNull(versionKey + " AdNetworkManager", adNet);
                Assert.assertEquals(versionKey + " AdNetworkManager", launchAd.getString("AdNetworkManager"), adNet.getClassName());

                DexMethod isShowLaunchAd = bridge.getMethodOrNull("launchad_is_show",
                        findMethod -> findMethod.searchPackages("com.zhihu.android.app.util")
                                .matcher(new MethodMatcher().name("isShowLaunchAd").paramTypes().returnType(boolean.class)));
                Assert.assertNotNull(versionKey + " isShowLaunchAd", isShowLaunchAd);
                Assert.assertTrue(versionKey + " isShowLaunchAd",
                        launchAd.getString("isShowLaunchAd").startsWith(isShowLaunchAd.getClassName() + "#isShowLaunchAd("));

                // 3. StatusBar
                JSONObject statusBar = ver.getJSONObject("StatusBar");
                DexClass combinedDrawable = bridge.getClassOrNull("statusbar_combined_drawable",
                        findClass -> findClass.searchPackages("com.zhihu.android.base.util")
                                .matcher(new ClassMatcher()
                                        .className("$a", StringMatchType.EndsWith)
                                        .superClass(LayerDrawable.class.getName())));
                Assert.assertNotNull(versionKey + " CombinedDrawable", combinedDrawable);
                Assert.assertEquals(versionKey + " CombinedDrawable", statusBar.getString("CombinedDrawable"), combinedDrawable.getClassName());

                // 4. NavRes.BottomNav
                JSONObject navRes = ver.getJSONObject("NavRes");
                DexClass bottomNav = bridge.getClassOrNull("navres_bottom_nav",
                        findClass -> findClass.searchPackages("com.zhihu.android.bottomnav")
                                .matcher(new ClassMatcher()
                                        .fields(new FieldsMatcher().add(new FieldMatcher().name("a").type(boolean.class)))
                                        .methods(new MethodsMatcher().add(new MethodMatcher().name("b").paramTypes()))));
                Assert.assertNotNull(versionKey + " BottomNav", bottomNav);
                Assert.assertEquals(versionKey + " BottomNav", navRes.getString("BottomNav"), bottomNav.getClassName());

                // 5. Horizontal.UserAction
                JSONObject horizontal = ver.getJSONObject("Horizontal");
                if (!horizontal.isNull("UserAction")) {
                    DexClass userAction = bridge.getClassOrNull("horizontal_user_action",
                            findClass -> findClass.searchPackages("com.zhihu.android.bootstrap.vertical_pager")
                                    .matcher(new ClassMatcher().fields(new FieldsMatcher()
                                            .add(new FieldMatcher().name("DRAG_UP"))
                                            .add(new FieldMatcher().name("DRAG_DOWN")))));
                    Assert.assertNotNull(versionKey + " UserAction", userAction);
                    Assert.assertEquals(versionKey + " UserAction", horizontal.getString("UserAction"), userAction.getClassName());
                }

                // 6. FullScreen (when present, e.g. 11.17.0)
                JSONObject fullScreen = ver.getJSONObject("FullScreen");
                if (!fullScreen.isNull("ClearScreenHelper_lambda")) {
                    DexClass clearHelper = bridge.getClassOrNull("fullscreen_clear_screen_helper",
                            findClass -> findClass.searchPackages("com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen")
                                    .matcher(new ClassMatcher().methods(new MethodsMatcher().add(
                                            new MethodMatcher().paramTypes(Context.class, ViewGroup.class, View.class).returnType(void.class)
                                    ))));
                    Assert.assertNotNull(versionKey + " ClearScreenHelper", clearHelper);
                    Assert.assertEquals(versionKey + " ClearScreenHelper_lambda",
                            fullScreen.getString("ClearScreenHelper_lambda"), clearHelper.getClassName() + "$c");
                }

                // 7. AnswerAd.shouldInterceptRequest
                String iZhihuWebViewName = ver.getJSONObject("Helper").getString("IZhihuWebView");
                String expectedAnswerAd = ver.getJSONObject("AnswerAd").getString("shouldInterceptRequest");
                String appViewSuper = expectedAnswerAd.substring(0, expectedAnswerAd.indexOf('$'));
                DexMethod answerAdMethod = bridge.getMethodOrNull("answerad_should_intercept_request",
                        findMethod -> findMethod.searchPackages(appViewSuper.substring(0, appViewSuper.lastIndexOf('.')))
                                .matcher(new MethodMatcher()
                                        .declaredClass(new ClassMatcher().className(appViewSuper + "$", StringMatchType.StartsWith))
                                        .paramTypes(iZhihuWebViewName, WebResourceRequest.class.getName())
                                        .returnType(WebResourceResponse.class)));
                Assert.assertNotNull(versionKey + " AnswerAd.shouldInterceptRequest", answerAdMethod);
                Assert.assertTrue(versionKey + " AnswerAd.shouldInterceptRequest",
                        expectedAnswerAd.startsWith(answerAdMethod.getClassName() + "#" + answerAdMethod.getName() + "("));

                // 8. ExternLink.openUrl2
                String expectedOpenUrl2 = ver.getJSONObject("ExternLink").getString("openUrl2");
                DexMethod openUrl2 = bridge.getMethodOrNull("externlink_open_url2",
                        findMethod -> findMethod.searchPackages("com.zhihu.android.app.router")
                                .matcher(new MethodMatcher()
                                        .paramTypes(Context.class, Uri.class, boolean.class, boolean.class)
                                        .returnType(boolean.class)));
                Assert.assertNotNull(versionKey + " ExternLink.openUrl2", openUrl2);
                Assert.assertTrue(versionKey + " ExternLink.openUrl2",
                        expectedOpenUrl2.startsWith(openUrl2.getClassName() + "#" + openUrl2.getName() + "("));

                // 9. Article.ContentMixAdapter
                JSONObject article = ver.getJSONObject("Article");
                if (!article.isNull("ContentMixAdapter")) {
                    ClassMatcher getItemCountMatcher = new ClassMatcher().methods(new MethodsMatcher().add(
                            new MethodMatcher().name("getItemCount").paramTypes().returnType(int.class)));
                    DexClass mixAdapter = bridge.getClassOrNull("article_content_mix_adapter",
                            findClass -> findClass.searchPackages("com.zhihu.android.mix")
                                    .matcher(new ClassMatcher()
                                            .fields(new FieldsMatcher().add(new FieldMatcher().type("androidx.fragment.app.Fragment")))
                                            .anyOf(getItemCountMatcher, new ClassMatcher().superClass(getItemCountMatcher))));
                    Assert.assertNotNull(versionKey + " Article.ContentMixAdapter", mixAdapter);
                    Assert.assertEquals(versionKey + " Article.ContentMixAdapter", article.getString("ContentMixAdapter"), mixAdapter.getClassName());
                }

                // 10. Horizontal.NextBtnClickListener (when obfuscated in 11.17.0)
                if ("com.zhihu.android.answer.module.content.c1".equals(horizontal.getString("NextBtnClickListener"))) {
                    DexClass nextBtn = bridge.getClassOrNull("horizontal_next_btn_click_listener",
                            findClass -> findClass.searchPackages("com.zhihu.android.answer.module.content")
                                    .matcher(new ClassMatcher()
                                            .interfaces(new InterfacesMatcher().add(View.OnClickListener.class.getName()))
                                            .methods(new MethodsMatcher().add(
                                                    new MethodMatcher().name("onClick").paramTypes(View.class).returnType(void.class)
                                            ))));
                    Assert.assertNotNull(versionKey + " NextBtnClickListener", nextBtn);
                    Assert.assertEquals(versionKey + " NextBtnClickListener",
                            horizontal.getString("NextBtnClickListener"), nextBtn.getClassName());
                }

                // 11. NavRes.FeedConfigManager (when present, e.g. 11.17.0)
                if (!navRes.isNull("FeedConfigManager")) {
                    java.util.List<DexMethod> candidates = bridge.getMethodsOrEmpty("navres_feed_config_candidates",
                            findMethod -> findMethod.searchPackages("com.zhihu.android")
                                    .matcher(new MethodMatcher().name("<init>").paramCount(6, 6)));
                    String matched = null;
                    for (DexMethod dm : candidates) {
                        String clsName = dm.getClassName();
                        if (clsName.indexOf('.', "com.zhihu.android.".length()) >= 0) {
                            continue;
                        }
                        java.util.List<String> pts = dm.getParamTypeNames();
                        if (pts.size() == 6
                                && String.class.getName().equals(pts.get(0))
                                && String.class.getName().equals(pts.get(1))
                                && "long".equals(pts.get(2))
                                && "long".equals(pts.get(3))
                                && pts.get(4).equals(pts.get(5))) {
                            matched = clsName;
                            break;
                        }
                    }
                    Assert.assertEquals(versionKey + " NavRes.FeedConfigManager", navRes.getString("FeedConfigManager"), matched);
                }

                // 12. AutoRefresh.ui2_refreshWithType (via addCaller from FeedFragment.refresh)
                JSONObject autoRefresh = ver.getJSONObject("AutoRefresh");
                if (!autoRefresh.isNull("ui2_refreshWithType")) {
                    DexMethod refreshWithType = bridge.getMethodOrNull("autorefresh_ui2_refresh_with_type",
                            findMethod -> findMethod.searchPackages("com.zhihu.android.app.feed.ui2.feed")
                                    .matcher(new MethodMatcher()
                                            .declaredClass("com.zhihu.android.app.feed.ui2.feed.FeedFragment")
                                            .returnType(void.class)
                                            .paramCount(2, 2)
                                            .addCaller(new MethodMatcher()
                                                    .declaredClass("com.zhihu.android.app.feed.ui2.feed.FeedFragment")
                                                    .name("refresh")
                                                    .paramTypes(boolean.class))));
                    Assert.assertNotNull(versionKey + " AutoRefresh.ui2_refreshWithType", refreshWithType);
                    Assert.assertTrue(versionKey + " AutoRefresh.ui2_refreshWithType",
                            autoRefresh.getString("ui2_refreshWithType").startsWith(refreshWithType.getClassName() + "#" + refreshWithType.getName() + "("));
                }

                // 13. ZhihuPreference (PreferenceManager, PreferenceInflater, Listeners)
                JSONObject zp = ver.getJSONObject("ZhihuPreference");
                DexMethod onChange = bridge.getMethodOrNull("pref_on_change_listener",
                        findMethod -> findMethod.searchPackages("androidx.preference")
                                .matcher(new MethodMatcher()
                                        .declaredClass(new ClassMatcher()
                                                .className("androidx.preference.Preference$", StringMatchType.StartsWith)
                                                .modifiers(Modifier.INTERFACE, MatchType.Contains))
                                        .paramTypes("androidx.preference.Preference", Object.class.getName())
                                        .returnType(boolean.class)));
                Assert.assertNotNull(versionKey + " OnPreferenceChangeListener", onChange);
                Assert.assertEquals(versionKey + " OnPreferenceChangeListener", zp.getString("OnPreferenceChangeListener"), onChange.getClassName());

                DexMethod onClick = bridge.getMethodOrNull("pref_on_click_listener",
                        findMethod -> findMethod.searchPackages("androidx.preference")
                                .matcher(new MethodMatcher()
                                        .declaredClass(new ClassMatcher()
                                                .className("androidx.preference.Preference$", StringMatchType.StartsWith)
                                                .modifiers(Modifier.INTERFACE, MatchType.Contains))
                                        .paramTypes("androidx.preference.Preference")
                                        .returnType(boolean.class)));
                Assert.assertNotNull(versionKey + " OnPreferenceClickListener", onClick);
                Assert.assertEquals(versionKey + " OnPreferenceClickListener", zp.getString("OnPreferenceClickListener"), onClick.getClassName());
                Assert.assertEquals(versionKey + " onPreferenceClick_MethodName", zp.getString("onPreferenceClick_MethodName"), onClick.getName());

                DexClass prefManager = bridge.getClassOrNull("pref_manager",
                        findClass -> findClass.searchPackages("androidx.preference")
                                .matcher(new ClassMatcher()
                                        .fields(new FieldsMatcher().add(new FieldMatcher().type(SharedPreferences.class.getName())))
                                        .methods(new MethodsMatcher()
                                                .add(new MethodMatcher().name("<init>").paramTypes(Context.class))
                                                .add(new MethodMatcher().paramTypes(String.class).returnType(void.class)))));
                Assert.assertNotNull(versionKey + " PreferenceManager", prefManager);
                Assert.assertEquals(versionKey + " PreferenceManager", zp.getString("PreferenceManager"), prefManager.getClassName());

                DexMethod inflate = bridge.getMethodOrNull("pref_inflate",
                        findMethod -> findMethod.searchPackages("androidx.preference")
                                .matcher(new MethodMatcher()
                                        .paramTypes(XmlPullParser.class.getName(), "androidx.preference.PreferenceGroup")
                                        .returnType("androidx.preference.Preference")));
                Assert.assertNotNull(versionKey + " PreferenceInflater.inflate", inflate);
                Assert.assertEquals(versionKey + " PreferenceInflater", zp.getString("PreferenceInflater"), inflate.getClassName());

                DexClass seekBarListener = bridge.getClassOrNull("pref_seekbar_listener",
                        findClass -> findClass.searchPackages("androidx.preference")
                                .matcher(new ClassMatcher()
                                        .className("androidx.preference.SeekBarPreference$", StringMatchType.StartsWith)
                                        .interfaces(new InterfacesMatcher().add(SeekBar.OnSeekBarChangeListener.class.getName()))));
                Assert.assertNotNull(versionKey + " OnSeekBarChangeListener", seekBarListener);
                Assert.assertEquals(versionKey + " OnSeekBarChangeListener", zp.getString("OnSeekBarChangeListener"), seekBarListener.getClassName());
            }
            count++;
        }
        Assert.assertEquals(15, count);
        Assert.assertFalse(cache.getAllKeys().isEmpty());

        // Verify CacheBridge hits cache on 11.17.0 without reading APK file
        DexKitHelper.initForTest(cache, "zhihu:41712", "/data/local/tmp/does_not_exist.apk");
        try (RecyclableBridge bridge = DexKitHelper.openBridge()) {
            DexMethod cached = bridge.getMethodOrNull("launchad_is_show",
                    findMethod -> findMethod.searchPackages("com.zhihu.android.app.util")
                            .matcher(new MethodMatcher().name("isShowLaunchAd").paramTypes().returnType(boolean.class)));
            Assert.assertNotNull(cached);
            Assert.assertEquals("com.zhihu.android.app.util.od", cached.getClassName());
        }
    }
}
