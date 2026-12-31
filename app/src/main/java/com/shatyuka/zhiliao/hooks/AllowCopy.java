package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class AllowCopy implements IHook {
    static Method ContentUtils_b;

    @Override
    public String getName() {
        return "允许复制";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        Class<?> ContentUtils = classLoader.loadClass("com.zhihu.android.content.utils.k");
        Class<?> ZHObject = classLoader.loadClass("com.zhihu.android.api.model.ZHObject");
        ContentUtils_b = ContentUtils.getDeclaredMethod("b", ZHObject);
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookMethod(ContentUtils_b, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_allowcopy", false)) {
                    param.setResult(false);
                }
            }
        });
    }
}
