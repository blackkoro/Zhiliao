package com.shatyuka.zhiliao.hooks;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.shatyuka.zhiliao.DexKitHelper;
import com.shatyuka.zhiliao.Helper;

import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;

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
        Class<?> helper = DexKitHelper.getClassOrNull(classLoader, "fullscreen_clear_screen_helper",
                findClass -> findClass.searchPackages("com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen")
                        .matcher(new ClassMatcher().methods(new MethodsMatcher().add(
                                new MethodMatcher().paramTypes(Context.class, ViewGroup.class, View.class).returnType(void.class)
                        ))));
        if (helper != null) {
            try {
                ClearScreenHelper_lambda = classLoader.loadClass(helper.getName() + "$c");
            } catch (ClassNotFoundException ignored) {
            }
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
