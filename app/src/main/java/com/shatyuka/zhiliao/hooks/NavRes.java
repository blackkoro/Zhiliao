package com.shatyuka.zhiliao.hooks;

import android.view.View;

import com.shatyuka.zhiliao.DexKitHelper;
import com.shatyuka.zhiliao.Helper;

import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.FieldsMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;
import org.luckypray.dexkit.wrap.DexMethod;

import java.util.List;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class NavRes implements IHook {
    static Class<?> BottomNav;
    static Class<?> BottomNavBgViewExploreA;
    static Class<?> FeedConfigManager;

    static Field BottomNavBgViewExploreA_right;
    static Field BottomNavBgViewExploreA_center;

    @Override
    public String getName() {
        return "导航栏样式";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        BottomNav = DexKitHelper.getClassOrNull(classLoader, "navres_bottom_nav",
                findClass -> findClass.searchPackages("com.zhihu.android.bottomnav")
                        .matcher(new ClassMatcher()
                                .fields(new FieldsMatcher().add(new FieldMatcher().name("a").type(boolean.class)))
                                .methods(new MethodsMatcher().add(new MethodMatcher().name("b").paramTypes()))));
        if (BottomNav == null) {
            throw new ClassNotFoundException("com.zhihu.android.bottomnav.BottomNav");
        }
        try {
            BottomNavBgViewExploreA = classLoader.loadClass("com.zhihu.android.bottomnav.core.explore.BottomNavBgViewExploreA");
            try {
                BottomNavBgViewExploreA_right = BottomNavBgViewExploreA.getDeclaredField("b");
                BottomNavBgViewExploreA_right.setAccessible(true);
                BottomNavBgViewExploreA_center = BottomNavBgViewExploreA.getDeclaredField("c");
                BottomNavBgViewExploreA_center.setAccessible(true);
            } catch (NoSuchFieldException e) {
                BottomNavBgViewExploreA_right = BottomNavBgViewExploreA.getDeclaredField("l");
                BottomNavBgViewExploreA_right.setAccessible(true);
                BottomNavBgViewExploreA_center = BottomNavBgViewExploreA.getDeclaredField("m");
                BottomNavBgViewExploreA_center.setAccessible(true);
            }
        } catch (Throwable ignored) {
        }
        try {
            List<DexMethod> candidates = DexKitHelper.getMethodsOrEmpty("navres_feed_config_candidates",
                    findMethod -> findMethod.searchPackages("com.zhihu.android")
                            .matcher(new MethodMatcher()
                                    .name("<init>")
                                    .paramCount(6, 6)));
            for (DexMethod dm : candidates) {
                String clsName = dm.getClassName();
                if (clsName.indexOf('.', "com.zhihu.android.".length()) >= 0) {
                    continue;
                }
                List<String> pts = dm.getParamTypeNames();
                if (pts.size() == 6
                        && String.class.getName().equals(pts.get(0))
                        && String.class.getName().equals(pts.get(1))
                        && "long".equals(pts.get(2))
                        && "long".equals(pts.get(3))
                        && pts.get(4).equals(pts.get(5))) {
                    FeedConfigManager = classLoader.loadClass(clsName);
                    break;
                }
            }
        } catch (ClassNotFoundException ignored) {
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_navres", false)) {
            XposedHelpers.findAndHookMethod(BottomNav, "b", XC_MethodReplacement.returnConstant(null));
            if (FeedConfigManager != null) {
                XposedBridge.hookAllConstructors(FeedConfigManager, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        param.args[3] = 0;
                    }
                });
            }
        }

        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_nipple", false)) {
            if (BottomNavBgViewExploreA != null) {
                XposedHelpers.findAndHookMethod(BottomNavBgViewExploreA, "setBackground", boolean.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        View right = (View) BottomNavBgViewExploreA_right.get(param.thisObject);
                        View center = (View) BottomNavBgViewExploreA_center.get(param.thisObject);
                        if (right != null && center != null) {
                            center.setBackground(right.getBackground());
                        }
                    }
                });
            }
        }
    }
}
