package com.shatyuka.zhiliao;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.luckypray.dexkit.DexKitCacheBridge;
import org.luckypray.dexkit.DexKitCacheBridge.Cache;
import org.luckypray.dexkit.DexKitCacheBridge.CacheFailurePolicy;
import org.luckypray.dexkit.DexKitCacheBridge.CachePolicy;
import org.luckypray.dexkit.DexKitCacheBridge.RecyclableBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindField;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.wrap.DexClass;
import org.luckypray.dexkit.wrap.DexField;
import org.luckypray.dexkit.wrap.DexMethod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public final class DexKitHelper {
    private static final String PREFS_NAME = "zhiliao_dexkit_cache";
    private static final String KEY_LAST_TAG = "__zhiliao_last_app_tag__";
    private static final String LIST_PREFIX = "__list__:";

    private static volatile boolean libraryLoaded = false;
    private static volatile boolean cacheInitialized = false;
    private static volatile String currentAppTag;
    private static volatile String currentApkPath;
    private static final ThreadLocal<RecyclableBridge> sessionBridge = new ThreadLocal<>();

    private DexKitHelper() {
    }

    public static synchronized void ensureLibraryLoaded(String modulePath) {
        if (libraryLoaded) {
            return;
        }
        try {
            System.loadLibrary("dexkit");
            libraryLoaded = true;
            return;
        } catch (UnsatisfiedLinkError ignored) {
        }

        if (modulePath != null && !modulePath.isEmpty()) {
            String dir = modulePath.substring(0, modulePath.lastIndexOf('/'));
            List<String> candidates = new ArrayList<>();
            for (String abi : Build.SUPPORTED_ABIS) {
                String libDir = abiToLibDir(abi);
                if (libDir != null) {
                    candidates.add(dir + "/lib/" + libDir + "/libdexkit.so");
                }
                candidates.add(modulePath + "!/lib/" + abi + "/libdexkit.so");
            }
            for (String path : candidates) {
                try {
                    System.load(path);
                    libraryLoaded = true;
                    return;
                } catch (Throwable ignored) {
                }
            }
        }
        throw new UnsatisfiedLinkError("Failed to load libdexkit.so");
    }

    private static String abiToLibDir(String abi) {
        switch (abi) {
            case "arm64-v8a":
                return "arm64";
            case "armeabi-v7a":
                return "arm";
            case "x86_64":
                return "x86_64";
            case "x86":
                return "x86";
            default:
                return null;
        }
    }

    public static synchronized void init(Context context, String modulePath, int versionCode, String apkPath) {
        ensureLibraryLoaded(modulePath);
        String newTag = "zhihu:" + versionCode;
        if (!cacheInitialized) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String lastTag = prefs.getString(KEY_LAST_TAG, null);
            DexKitCacheBridge.setIdleTimeoutMillis(5_000L);
            DexKitCacheBridge.setCachePolicy(new CachePolicy(true, CacheFailurePolicy.NONE));
            DexKitCacheBridge.init(new PrefsCache(prefs));
            if (lastTag != null && !lastTag.equals(newTag)) {
                DexKitCacheBridge.clearCache(lastTag);
            }
            prefs.edit().putString(KEY_LAST_TAG, newTag).apply();
            cacheInitialized = true;
        }
        currentAppTag = newTag;
        currentApkPath = apkPath;
    }

    public static synchronized void initForTest(Cache cache, String appTag, String apkPath) {
        ensureLibraryLoaded(null);
        if (!cacheInitialized) {
            DexKitCacheBridge.setIdleTimeoutMillis(5_000L);
            DexKitCacheBridge.setCachePolicy(new CachePolicy(true, CacheFailurePolicy.NONE));
            DexKitCacheBridge.init(cache);
            cacheInitialized = true;
        }
        currentAppTag = appTag;
        currentApkPath = apkPath;
    }

    public static boolean isInitialized() {
        return cacheInitialized;
    }

    public static RecyclableBridge openBridge() {
        return DexKitCacheBridge.create(currentAppTag, currentApkPath);
    }

    public static void openSession() {
        if (sessionBridge.get() == null) {
            sessionBridge.set(openBridge());
        }
    }

    public static void closeSession() {
        RecyclableBridge bridge = sessionBridge.get();
        if (bridge != null) {
            sessionBridge.remove();
            bridge.close();
        }
    }

    public static Class<?> getClassOrNull(ClassLoader classLoader, String key,
                                          RecyclableBridge.FindClassBuilder builder) {
        RecyclableBridge active = sessionBridge.get();
        if (active != null) {
            return getClassOrNull(active, classLoader, key, builder);
        }
        try (RecyclableBridge bridge = openBridge()) {
            return getClassOrNull(bridge, classLoader, key, builder);
        }
    }

    public static Method getMethodOrNull(ClassLoader classLoader, String key,
                                         RecyclableBridge.FindMethodBuilder builder) {
        RecyclableBridge active = sessionBridge.get();
        if (active != null) {
            return getMethodOrNull(active, classLoader, key, builder);
        }
        try (RecyclableBridge bridge = openBridge()) {
            return getMethodOrNull(bridge, classLoader, key, builder);
        }
    }

    public static Field getFieldOrNull(ClassLoader classLoader, String key,
                                       RecyclableBridge.FindFieldBuilder builder) {
        RecyclableBridge active = sessionBridge.get();
        if (active != null) {
            return getFieldOrNull(active, classLoader, key, builder);
        }
        try (RecyclableBridge bridge = openBridge()) {
            return getFieldOrNull(bridge, classLoader, key, builder);
        }
    }

    public static List<DexMethod> getMethodsOrEmpty(String key, RecyclableBridge.FindMethodBuilder builder) {
        RecyclableBridge active = sessionBridge.get();
        if (active != null) {
            return active.getMethodsOrEmpty(key, builder);
        }
        try (RecyclableBridge bridge = openBridge()) {
            return bridge.getMethodsOrEmpty(key, builder);
        }
    }

    public static Class<?> getClassOrNull(RecyclableBridge bridge, ClassLoader classLoader, String key,
                                          RecyclableBridge.FindClassBuilder builder) {
        DexClass dexClass = bridge.getClassOrNull(key, builder);
        if (dexClass == null) {
            return null;
        }
        try {
            return dexClass.getInstance(classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    public static Method getMethodOrNull(RecyclableBridge bridge, ClassLoader classLoader, String key,
                                         RecyclableBridge.FindMethodBuilder builder) {
        DexMethod dexMethod = bridge.getMethodOrNull(key, builder);
        if (dexMethod == null) {
            return null;
        }
        try {
            return dexMethod.getMethodInstance(classLoader);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public static Field getFieldOrNull(RecyclableBridge bridge, ClassLoader classLoader, String key,
                                       RecyclableBridge.FindFieldBuilder builder) {
        DexField dexField = bridge.getFieldOrNull(key, builder);
        if (dexField == null) {
            return null;
        }
        try {
            Field field = dexField.getFieldInstance(classLoader);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    public static final class PrefsCache implements Cache {
        private final SharedPreferences prefs;

        public PrefsCache(SharedPreferences prefs) {
            this.prefs = prefs;
        }

        @Override
        public synchronized String getString(String key, String defaultValue) {
            return prefs.getString(key, defaultValue);
        }

        @Override
        public synchronized void putString(String key, String value) {
            prefs.edit().putString(key, value).apply();
        }

        @Override
        public synchronized List<String> getStringList(String key, List<String> defaultValue) {
            String raw = prefs.getString(LIST_PREFIX + key, null);
            if (raw == null) {
                return defaultValue;
            }
            try {
                JSONArray arr = new JSONArray(raw);
                List<String> list = new ArrayList<>(arr.length());
                for (int i = 0; i < arr.length(); i++) {
                    list.add(arr.getString(i));
                }
                return list;
            } catch (Exception e) {
                return defaultValue;
            }
        }

        @Override
        public synchronized void putStringList(String key, List<String> value) {
            JSONArray arr = new JSONArray(value);
            prefs.edit().putString(LIST_PREFIX + key, arr.toString()).apply();
        }

        @Override
        public synchronized void remove(String key) {
            prefs.edit().remove(key).remove(LIST_PREFIX + key).apply();
        }

        @Override
        public synchronized Collection<String> getAllKeys() {
            List<String> keys = new ArrayList<>();
            for (String k : prefs.getAll().keySet()) {
                if (KEY_LAST_TAG.equals(k)) {
                    continue;
                }
                if (k.startsWith(LIST_PREFIX)) {
                    keys.add(k.substring(LIST_PREFIX.length()));
                } else {
                    keys.add(k);
                }
            }
            return Collections.unmodifiableList(keys);
        }

        @Override
        public synchronized void clearAll() {
            prefs.edit().clear().apply();
        }
    }
}
