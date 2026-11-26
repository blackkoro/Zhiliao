package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.DexKitHelper;
import com.shatyuka.zhiliao.Helper;

import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.FieldsMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class Article implements IHook {
    static Class<?> ContentMixAdapter;
    static Class<?> ContentMixPagerFragment;

    static Method getItemCount;

    static Field ContentMixAdapter_fragment;
    static Field ContentMixPagerFragment_type;

    @Override
    public String getName() {
        return "精简文章页面";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        if (Helper.versionCode > 2614) {
            Class<?> Fragment = classLoader.loadClass("androidx.fragment.app.Fragment");
            ClassMatcher getItemCountMatcher = new ClassMatcher().methods(new MethodsMatcher().add(
                    new MethodMatcher().name("getItemCount").paramTypes().returnType(int.class)));
            ContentMixAdapter = DexKitHelper.getClassOrNull(classLoader, "article_content_mix_adapter",
                    findClass -> findClass.searchPackages("com.zhihu.android.mix")
                            .matcher(new ClassMatcher()
                                    .fields(new FieldsMatcher().add(new FieldMatcher().type(Fragment.getName())))
                                    .anyOf(getItemCountMatcher, new ClassMatcher().superClass(getItemCountMatcher))));
            if (ContentMixAdapter == null) {
                throw new ClassNotFoundException("com.zhihu.android.mix.adapter.ContentMixAdapter");
            }
            getItemCount = ContentMixAdapter.getMethod("getItemCount");
            ContentMixPagerFragment = classLoader.loadClass("com.zhihu.android.mix.fragment.ContentMixPagerFragment");
            ContentMixAdapter_fragment = Helper.findFieldByType(ContentMixAdapter, Fragment);
            if (ContentMixAdapter_fragment == null) {
                throw new NoSuchFieldException("fragment");
            }
            ContentMixAdapter_fragment.setAccessible(true);
            try {
                ContentMixPagerFragment_type = ContentMixPagerFragment.getField("c");
                if (ContentMixPagerFragment_type.getType() != String.class)
                    throw new NoSuchFieldException("type");
            } catch (NoSuchFieldException e) {
                ContentMixPagerFragment_type = ContentMixPagerFragment.getField("t");
                if (ContentMixPagerFragment_type.getType() != String.class)
                    throw new NoSuchFieldException("type");
            }
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.versionCode > 2614) { // after 6.61.0
            if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_article", false)) {
                XposedBridge.hookMethod(getItemCount, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (param.thisObject.getClass() == ContentMixAdapter && ContentMixPagerFragment_type.get(ContentMixAdapter_fragment.get(param.thisObject)) == "article")
                            param.setResult(1);
                    }
                });
            }
        }
    }
}
