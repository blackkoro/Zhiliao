package com.shatyuka.zhiliao;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.shatyuka.zhiliao.hooks.AnswerAd;
import com.shatyuka.zhiliao.hooks.AnswerListAd;
import com.shatyuka.zhiliao.hooks.Article;
import com.shatyuka.zhiliao.hooks.AutoRefresh;
import com.shatyuka.zhiliao.hooks.ColorMode;
import com.shatyuka.zhiliao.hooks.CommentAd;
import com.shatyuka.zhiliao.hooks.CustomFilter;
import com.shatyuka.zhiliao.hooks.ExternLink;
import com.shatyuka.zhiliao.hooks.FeedAd;
import com.shatyuka.zhiliao.hooks.FeedTopHotBanner;
import com.shatyuka.zhiliao.hooks.FollowButton;
import com.shatyuka.zhiliao.hooks.FullScreen;
import com.shatyuka.zhiliao.hooks.HeadZoneBanner;
import com.shatyuka.zhiliao.hooks.Horizontal;
import com.shatyuka.zhiliao.hooks.HotBanner;
import com.shatyuka.zhiliao.hooks.IHook;
import com.shatyuka.zhiliao.hooks.LaunchAd;
import com.shatyuka.zhiliao.hooks.LiveButton;
import com.shatyuka.zhiliao.hooks.MineHybridView;
import com.shatyuka.zhiliao.hooks.NavButton;
import com.shatyuka.zhiliao.hooks.NavRes;
import com.shatyuka.zhiliao.hooks.NextAnswer;
import com.shatyuka.zhiliao.hooks.RedDot;
import com.shatyuka.zhiliao.hooks.SearchAd;
import com.shatyuka.zhiliao.hooks.ShareAd;
import com.shatyuka.zhiliao.hooks.StatusBar;
import com.shatyuka.zhiliao.hooks.Tag;
import com.shatyuka.zhiliao.hooks.ThirdPartyLogin;
import com.shatyuka.zhiliao.hooks.VIPBanner;
import com.shatyuka.zhiliao.hooks.WebView;
import com.shatyuka.zhiliao.hooks.ZhihuPreference;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;

import dalvik.system.PathClassLoader;

@RunWith(AndroidJUnit4.class)
public class AllHooksSmokeTest {
    private static final IHook[] TESTABLE_HOOKS = {
            new ZhihuPreference(),
            new LaunchAd(),
            new CustomFilter(),
            new FeedAd(),
            new AnswerListAd(),
            new CommentAd(),
            new AnswerAd(),
            new ShareAd(),
            new LiveButton(),
            new Horizontal(),
            new NextAnswer(),
            new RedDot(),
            new ExternLink(),
            new VIPBanner(),
            new NavButton(),
            new HotBanner(),
            new ColorMode(),
            new Article(),
            new Tag(),
            new SearchAd(),
            new StatusBar(),
            new ThirdPartyLogin(),
            new AutoRefresh(),
            new NavRes(),
            new WebView(),
            new FeedTopHotBanner(),
            new HeadZoneBanner(),
            new MineHybridView(),
            new FollowButton(),
            new FullScreen()
    };

    private static void resetState(Class<? extends IHook> clazz) throws IllegalAccessException {
        for (Field field : clazz.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers())) {
                Class<?> type = field.getType();
                if (type == Class.class || type == Method.class || type == Field.class) {
                    field.setAccessible(true);
                    field.set(null, null);
                }
            }
        }
    }

    @Test
    public void testAllHooksWithPathClassLoader() throws Throwable {
        File dir = new File("/data/local/tmp/zhiliao_test");
        File[] apks = dir.listFiles((d, name) -> name.endsWith(".apk"));
        Assert.assertNotNull("Test directory missing: " + dir.getAbsolutePath(), apks);
        Assert.assertTrue("No test APKs found", apks.length > 0);

        Arrays.sort(apks, Comparator.comparingInt(f -> {
            String n = f.getName();
            return Integer.parseInt(n.substring(n.lastIndexOf(' ') + 1, n.lastIndexOf('.')));
        }));

        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DexKitBaselineTest.MemoryCache cache = DexKitBaselineTest.SHARED_CACHE;

        for (File apk : apks) {
            String name = apk.getName();
            int vcode = Integer.parseInt(name.substring(name.lastIndexOf(' ') + 1, name.lastIndexOf('.')));
            DexKitHelper.initForTest(cache, "zhihu:" + vcode, apk.getAbsolutePath());
            Helper.versionCode = vcode;
            Helper.prefs = ctx.getSharedPreferences("zhiliao_test_prefs", Context.MODE_PRIVATE);

            PathClassLoader cl = new PathClassLoader(apk.getAbsolutePath(), ctx.getClassLoader());
            DexKitHelper.openSession();
            try {
                Helper.initSharedClasses(cl);
                for (IHook hook : TESTABLE_HOOKS) {
                    resetState(hook.getClass());
                    try {
                        hook.init(cl);
                    } catch (Throwable e) {
                        throw new AssertionError(hook.getName() + " (" + hook.getClass().getSimpleName() + ") failed on " + name, e);
                    }
                }
            } finally {
                DexKitHelper.closeSession();
            }
        }
    }
}
