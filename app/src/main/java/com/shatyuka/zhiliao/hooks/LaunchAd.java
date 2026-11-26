package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.DexKitHelper;
import com.shatyuka.zhiliao.Helper;

import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.FieldsMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class LaunchAd implements IHook {
    static Class<?> AdNetworkManager;

    static Method isShowLaunchAd;

    @Override
    public String getName() {
        return "去启动页广告";
    }

    @Override
    public void init(final ClassLoader classLoader) throws Throwable {
        AdNetworkManager = DexKitHelper.getClassOrNull(classLoader, "launchad_network_manager",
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
        isShowLaunchAd = DexKitHelper.getMethodOrNull(classLoader, "launchad_is_show",
                findMethod -> findMethod.searchPackages("com.zhihu.android.app.util")
                        .matcher(new MethodMatcher().name("isShowLaunchAd").paramTypes().returnType(boolean.class)));
        if (AdNetworkManager == null) {
            throw new ClassNotFoundException("com.zhihu.android.sdk.launchad.AdNetworkManager");
        }
        if (isShowLaunchAd == null) {
            throw new NoSuchMethodException("com.zhihu.android.app.util.LaunchAdHelper.isShowLaunchAd()");
        }
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookMethod(isShowLaunchAd, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_launchad", true))
                    param.setResult(false);
            }
        });
        XposedHelpers.findAndHookMethod(AdNetworkManager, "a", int.class, long.class, long.class, String.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_launchad", true)) {
                    param.setResult("");
                }
            }
        });
    }
}
