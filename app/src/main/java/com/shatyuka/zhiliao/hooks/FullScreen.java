package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

public class FullScreen implements IHook {
    static Class<?> ClearScreenHelper_lambda;

    @Override
    public String getName() {
        return "禁止进入全屏模式";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        try {
            ClearScreenHelper_lambda = classLoader.loadClass("com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.d$c");
        } catch (ClassNotFoundException ignored) {
            Helper.findClass(classLoader, "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.",
                    (Class<?> clazz) -> {
                        if (Helper.getMethodByParameterTypes(clazz, android.content.Context.class, android.view.ViewGroup.class, android.view.View.class) != null) {
                            ClearScreenHelper_lambda = classLoader.loadClass(clazz.getName() + "$c");
                            return true;
                        }
                        return false;
                    });
        }
    }

    @Override
    public void hook() throws Throwable {
        if (ClearScreenHelper_lambda != null) {
            XposedHelpers.findAndHookMethod(ClearScreenHelper_lambda, "invoke", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (Helper.prefs.getBoolean("switch_fullscreen", false)) {
                        param.setResult(null);
                    }
                }
            });
        }
    }
}
