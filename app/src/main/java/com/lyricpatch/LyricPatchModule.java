package com.lyricpatch;

import com.lyricpatch.core.Conf;
import com.lyricpatch.core.CoverMonet;
import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Texts;

import android.content.Context;
import android.content.Intent;
import com.lyricpatch.hook.LyricScroll;
import com.lyricpatch.hook.LyricStyle;
import com.lyricpatch.hook.LyricSourceProxy;
import com.lyricpatch.lib.ConfKeys;
import com.lyricpatch.lib.Version;
import com.lyricpatch.source.LyricFetcher;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextSwitcher;
import android.widget.TextView;

import java.io.File;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * libxposed API 102 入口。
 * 1) hook SystemUI 的 LyricSourceFactory#create(String)，往源列表里插入自己的 LyricSource。
 * 2) hook LyricViewController#stopLyric()，顺手清掉上一首残留的翻译副标题（见 hookStopLyric）。
 * 3) hook LyricTextView#onDraw()，补上逐字模式缺的跑马灯，修长句被裁掉（见 hookWordScroll）。
 *
 * 冗余设计（都不依赖编译期 API 声明）：
 *  - classloader 用反射从 param 上取（不同框架版本方法名不一样）
 *  - 用 Class.forName 探测是不是 SystemUI，而不是读 param.getPackageName()
 */
public final class LyricPatchModule extends XposedModule {

    private static final String TAG = "LyricPatch";

    /** 日志里会打出来，方便确认装的是哪一版 */
    /** 版本号只在这里取：lib/Version.java 是全项目唯一来源 */
    private static final String VERSION = Version.NAME;
    private static final String CLS_FACTORY =
            "com.android.systemui.statusbar.phone.LyricSourceFactory";

    /** 状态栏歌词控制器：换歌后翻译残影就出在它身上 */
    private static final String CLS_CONTROLLER =
            "com.android.systemui.statusbar.phone.LyricViewController";

    /** ROM 的「显示翻译」：设备端模型 / 联网机翻，优先级高于源里自带的 tlyric */
    private static final String CLS_TRANSLATOR =
            "com.android.systemui.statusbar.phone.LyricTranslator";

    /** 状态栏歌词的那个自绘 TextView（跑马灯 + 逐字高亮都在它的 onDraw 里） */
    private static final String CLS_LYRIC_TEXT_VIEW =
            "com.android.systemui.util.LyricTextView";

    /** 本代装上的钩子，key 是钩住的方法本身：热更新时用它和旧句柄对账 */
    private static final Map<Executable, XposedInterface.HookHandle> sHooks = new HashMap<>();
    /** 安装期间临时借用：上一代留下的句柄，按 executable 取走一个少一个 */
    private static Map<Executable, XposedInterface.HookHandle> sOldHooks;
    private static ClassLoader sClassLoader;
    private static volatile boolean sInstalled;

    /** 当前歌词控制器：配置变化时用它重新取当前这首歌的歌词 */
    private static volatile java.lang.ref.WeakReference<Object> sController;
    private static final Handler sConfHandler = new Handler(Looper.getMainLooper());
    private static final Runnable sConfRefresh = LyricPatchModule::refreshCurrentLyrics;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(Log.INFO, TAG, "module loaded v" + VERSION, null);
    }

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        try {
            // API 102 直接给默认 ClassLoader，不用再反射试探
            ClassLoader cl = param.getDefaultClassLoader();

            // 不是 SystemUI 就安静跳过（只探测，不初始化）
            try {
                Class.forName(CLS_FACTORY, false, cl);
            } catch (Throwable notSystemUi) {
                return;
            }

            sClassLoader = cl;
            installCrashGuard();
            Conf.refreshEnabledSoon();
            install(cl, null);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed", t);
        }
    }

    /** LyricSourceFactory#create：把我们的源插到最前面 */
    private void hookFactorySource(ClassLoader cl) {
        try {
            Class<?> factory = Class.forName(CLS_FACTORY, false, cl);
            Method create = factory.getDeclaredMethod("create", String.class);
            final Object source = LyricSourceProxy.get(cl);
            if (source == null) {
                // 这一条必须看得见：代理没造出来 = 本次只会剩 ROM 自带的源
                Logs.w("我们的 LyricSource 没造出来，本次只剩 ROM 自带源");
            }

            mount(create, chain -> {
                String setting = null;
                List<?> args = chain.getArgs();
                if (args != null && !args.isEmpty() && args.get(0) instanceof CharSequence) {
                    setting = args.get(0).toString();
                }
                boolean emptySetting = setting == null || setting.trim().isEmpty();

                // 入口先打一条：只要钩子被调到就能看到，不看后面成不成
                if (Logs.isDebug()) {
                    log(Log.DEBUG, TAG, "create: enter setting='" + brief(setting) + "'", null);
                }

                List<Object> out = new ArrayList<>();

                // ① ROM 自己的源逐个包一层：没逐字就用我们的替换。
                //    proceeded 之后再抛异常也不能让整个 create 挂掉，否则连 ROM 源都没了
                try {
                    Object original = chain.proceed();
                    if (original instanceof List) {
                        for (Object o : (List<?>) original) {
                            out.add(LyricSourceProxy.wrap(cl, o));
                        }
                    }
                } catch (Throwable t) {
                    log(Log.WARN, TAG, "create: ROM 源列表拿不到", t);
                }

                // ② 我们的源永远排第一（列表为空时也能出词）
                Object src = null;
                try {
                    LyricFetcher.setUpstream(emptySetting ? null : setting);
                    src = source != null ? source : LyricSourceProxy.get(cl);
                    if (src != null) out.add(0, src);
                } catch (Throwable t) {
                    log(Log.WARN, TAG, "create: 插入我们的源失败", t);
                }

                if (Logs.isDebug()) {
                    log(Log.DEBUG, TAG, "create: total=" + out.size()
                            + " ours=" + (src != null), null);
                }
                return out;
            });

            // create 只有 47 条指令，很容易被 ART 内联进调用方，内联后钩子就收不到调用
            deoptimizeCallers(cl);

            log(Log.INFO, TAG, "hooked " + CLS_FACTORY + "#create", null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "hook LyricSourceFactory failed", t);
            // 签名一变这里一眼就能看出来
            try {
                Class<?> factory = Class.forName(CLS_FACTORY, false, cl);
                Logs.w("LyricSourceFactory 实际方法: " + methodSignatures(factory));
            } catch (Throwable ignored) {
                Logs.w("连 " + CLS_FACTORY + " 都找不到");
            }
        }
    }

    /**
     * 装上全部钩子。热更新时框架会把上一代的句柄交回来（oldHandles）：
     * 同一个方法直接 replaceHook 原子替换，旧钩子不会先消失、也没有空窗；
     * 上一代有、这一代不再需要的，最后统一 unhook。
     */
    private synchronized void install(ClassLoader cl, List<XposedInterface.HookHandle> oldHandles) {
        // 同一代里被重复调用就别再挂一遍，不然同一个方法会有两条 hook 链
        if (oldHandles == null && sInstalled) return;

        Map<Executable, XposedInterface.HookHandle> olds = new HashMap<>();
        if (oldHandles != null) {
            for (XposedInterface.HookHandle h : oldHandles) {
                if (h == null) continue;
                try {
                    olds.put(h.getExecutable(), h);
                } catch (Throwable ignored) {
                    // 拿不到 executable 的句柄就留着，框架下次自己处理
                }
            }
        }

        sHooks.clear();
        sOldHooks = olds;
        try {
            hookFactorySource(cl);
            hookConcreteSources(cl);
            hookStopLyric(cl);
            hookHolderText(cl);
            hookTranslator(cl);
            hookWordScroll(cl);
        } finally {
            sOldHooks = null;
        }

        // 这一代不再需要的旧钩子
        for (XposedInterface.HookHandle h : olds.values()) {
            try {
                h.unhook();
            } catch (Throwable ignored) {
                // unhook 幂等，失败也不影响出词
            }
        }

        sInstalled = true;

        // 一行把当前配置和钩子数说完，排查时先看这条
        try {
            log(Log.INFO, TAG, "ready: hooks=" + sHooks.size() + ", " + Logs.summary(), null);
        } catch (Throwable ignored) {
            // 配置读不到不影响出词
        }

        // hook 都装上了，告诉 App 侧“我活着”：设置页那个「已启用」就是看这个
        Conf.startReporting(VERSION);

        // 配置保存后立刻重取当前这首歌，翻译 / 源 / 逐字设置不用等下一首
        Conf.setChangedListener(() -> {
            Conf.refreshEnabled();
            // 用户手动打开总开关：清掉崩溃保护标记，立刻恢复
            if (Conf.bool(ConfKeys.ENABLED, true)) Conf.clearCrashMarker();
            requestConfRefresh();
        });
    }

    private static volatile boolean sCrashGuardInstalled;

    /**
     * 崩溃保护：SystemUI 里任何未捕获异常都会先记一份，再交给系统原来的处理器。
     * 记录方式：
     *  - 在 SystemUI 私有缓存写一个 90 秒内有效的标记，下一进程启动后模块直接变惰性，防崩溃循环；
     *  - 给模块 App 发广播，由它落日志、关总开关、发通知。
     */
    private void installCrashGuard() {
        if (sCrashGuardInstalled) return;
        sCrashGuardInstalled = true;
        try {
            Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                try {
                    reportCrash(thread, error);
                } catch (Throwable ignored) {
                    // 崩溃处理本身不能再抛
                }
                if (prev != null) {
                    try {
                        prev.uncaughtException(thread, error);
                    } catch (Throwable ignored) {
                        // 交回系统失败也不影响退出
                    }
                }
            });
            log(Log.INFO, TAG, "crash guard installed", null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "install crash guard failed", t);
        }
    }

    private static void reportCrash(Thread thread, Throwable error) {
        if (!Conf.bool(ConfKeys.CRASH_GUARD, true)) return;
        Context ctx = Conf.context();
        if (ctx == null) return;
        try {
            File marker = new File(ctx.getCacheDir(), "lyricpatch_systemui_crash");
            if (!marker.exists()) {
                //noinspection ResultOfMethodCallIgnored
                marker.createNewFile();
            }
            //noinspection ResultOfMethodCallIgnored
            marker.setLastModified(System.currentTimeMillis());
        } catch (Throwable ignored) {
            // 标记写不上就只靠广播
        }
        try {
            String stack = Log.getStackTraceString(error);
            Intent intent = new Intent("com.lyricpatch.SYSTEMUI_CRASH");
            intent.setPackage("com.lyricpatch");
            intent.putExtra("stack", stack.length() > 180_000 ? stack.substring(0, 180_000) : stack);
            intent.putExtra("thread", thread == null ? "" : thread.getName());
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
            // 广播发不出去也不能影响退出
        }
    }

    /**
     * 挂一个钩子。热更新时如果这个方法上一代已经钩过，优先 replaceHook：
     * 保留原来的优先级和 id，调用链里不会出现“旧的没了新的还没上”的空窗。
     */
    private void mount(Executable origin, XposedInterface.Hooker hooker) {
        // 总开关关掉（或刚崩过处于保护期）时所有钩子都直接放行：模块等于没装
        final XposedInterface.Hooker original = hooker;
        XposedInterface.Hooker guarded = chain -> {
            if (!Conf.enabled()) return chain.proceed();
            return original.intercept(chain);
        };
        hooker = guarded;
        XposedInterface.HookHandle prev = sOldHooks == null ? null : sOldHooks.remove(origin);
        XposedInterface.HookHandle handle = null;

        if (prev != null) {
            try {
                handle = prev.replaceHook(hooker);
                if (Logs.isDebug()) {
                    log(Log.DEBUG, TAG, "replaced " + shortName(origin), null);
                }
            } catch (Throwable t) {
                log(Log.WARN, TAG, "replaceHook failed, hook again: " + shortName(origin), t);
            }
        }

        if (handle == null) {
            try {
                handle = hook(origin).intercept(hooker);
            } catch (Throwable t) {
                log(Log.WARN, TAG, "hook failed: " + shortName(origin), t);
                return;
            }
        }

        if (handle != null) sHooks.put(origin, handle);
    }

    private static String shortName(Executable e) {
        if (e == null) return "null";
        return e.getDeclaringClass().getSimpleName() + "#" + e.getName();
    }

    /**
     * create 太短，容易在编译期被内联进这两个 lambda 里；
     * 反优化它们，保证运行时真的会走到被 hook 的 create。
     * 类名带 ROM 编译产物编号，找不到就算了（不影响其他钩子）。
     */
    private void deoptimizeCallers(ClassLoader cl) {
        String[] names = {
                "com.android.systemui.statusbar.phone.LyricViewController$$ExternalSyntheticLambda2",
                "com.android.systemui.statusbar.quickactions.island.media.domain.interactor" +
                        ".MediaControlChipInteractor$setupLyricsWorker$1$2$1$$ExternalSyntheticLambda0",
        };
        for (String name : names) {
            try {
                Class<?> type = Class.forName(name, false, cl);
                for (Method m : type.getDeclaredMethods()) {
                    if (m.getParameterCount() != 0) continue;
                    if (deoptimize(m)) Logs.i("deoptimize " + type.getSimpleName() + "#" + m.getName());
                }
            } catch (Throwable ignored) {
                // 类名对不上就算了
            }
        }
    }

    /** 日志用：把这个类的方法签名拼成一行，方便对照 ROM 实际长什么样 */
    private static String methodSignatures(Class<?> type) {
        StringBuilder sb = new StringBuilder();
        try {
            for (Method m : type.getDeclaredMethods()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(m.getName()).append('(');
                Class<?>[] ps = m.getParameterTypes();
                for (int i = 0; i < ps.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(ps[i].getSimpleName());
                }
                sb.append(')');
            }
        } catch (Throwable ignored) {
            // 拿不到就算了
        }
        return sb.toString();
    }

    /**
     * 热更新：代码换了，但 package 生命周期回调不会重放，钩子得自己重新装。
     * 上一代的句柄按方法对上（见 {@link #install}），classloader 也从句柄反推。
     */
    @Override
    public void onHotReloaded(XposedModuleInterface.HotReloadedParam param) {
        // 这个回调一抛异常就会被框架记成“热重载失败”，所以自己吃干净
        try {
            // SystemUI 还有 :screenshot 这类子进程，歌词只在主进程里出，别去凑那个“失败”
            String process = param.getProcessName();
            if (process != null && process.indexOf(':') >= 0) {
                log(Log.INFO, TAG, "hot reloaded @" + process + "：子进程，跳过", null);
                return;
            }

            List<XposedInterface.HookHandle> old = param.getOldHookHandles();

            ClassLoader cl = loaderOf(old);
            if (cl == null) cl = sClassLoader;
            if (cl == null) cl = appLoader();

            // 勾了“所有应用”时每个进程都会进来，只有 SystemUI 这个作用域需要重装
            if (cl == null || !isSystemUi(cl)) {
                log(Log.INFO, TAG, "hot reloaded @" + param.getProcessName()
                        + "：非 SystemUI，跳过", null);
                return;
            }
            sClassLoader = cl;

            log(Log.INFO, TAG, "hot reloaded v" + VERSION + " @" + param.getProcessName()
                    + " (old hooks=" + (old == null ? 0 : old.size()) + ")", null);
            install(cl, old);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hot reload failed", t);
        }
    }

    /**
     * 热更新前的回调（跑在<b>旧</b>代码里）。必须返回 true：
     * 装新 APK 触发的自动热更新，只有返回 true 才会继续。
     * 顺手把上一代的广播接收器摘掉，否则旧代码会一直挂在系统里回收不掉。
     */
    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        try {
            log(Log.INFO, TAG, "hot reloading: v" + VERSION, null);
            Conf.stopReporting();
        } catch (Throwable ignored) {
            // 幂等；摘接收器失败也得让框架继续
        }
        return true;
    }

    /** 这个进程里有没有 SystemUI 的类：作用域勾多了时用它区分要不要干活 */
    private static boolean isSystemUi(ClassLoader cl) {
        try {
            Class.forName(CLS_FACTORY, false, cl);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 旧句柄里反推 classloader：钩的都是 SystemUI 的类，随便取一个就够 */
    private static ClassLoader loaderOf(List<XposedInterface.HookHandle> handles) {
        if (handles == null) return null;
        for (XposedInterface.HookHandle h : handles) {
            if (h == null) continue;
            try {
                Executable e = h.getExecutable();
                if (e == null || e.getDeclaringClass() == null) continue;
                ClassLoader cl = e.getDeclaringClass().getClassLoader();
                if (cl != null) return cl;
            } catch (Throwable ignored) {
                // 试下一个
            }
        }
        return null;
    }

    /** 实在没有旧句柄时的兜底：SystemUI 进程里的 Application 就是它自己的 loader */
    private static ClassLoader appLoader() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getDeclaredMethod("currentApplication").invoke(null);
            if (app instanceof Context) return ((Context) app).getClassLoader();
        } catch (Throwable ignored) {
            // 下面再试线程上下文
        }
        try {
            return Thread.currentThread().getContextClassLoader();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** ROM 自带的三个具体源：直接 hook 它们的取词方法（不依赖工厂返回值） */
    private static final String[] CLS_SOURCES = {
            "com.android.systemui.statusbar.phone.AppleMusicLyricSource",
            "com.android.systemui.statusbar.phone.LrcLibLyricSource",
            "com.android.systemui.statusbar.phone.HttpLyricSource",
    };

    /**
     * 最底层的一道保险：不管 LyricSourceFactory#create 的返回值有没有被采用，
     * 只要 ROM 真去取词，就会进这三个类的 fetch/fetchEnhanced。
     * 拿到结果后：没逐字 → 换成我们自己的（含 yrc）；有逐字 → 原样放行。
     */
    private void hookConcreteSources(ClassLoader cl) {
        for (String name : CLS_SOURCES) {
            try {
                Class<?> type = Class.forName(name, false, cl);
                int count = 0;
                for (Method m : type.getDeclaredMethods()) {
                    boolean enhanced = "fetchEnhanced".equals(m.getName());
                    if (!enhanced && !"fetch".equals(m.getName())) continue;
                    if (m.getParameterCount() != 1) continue;

                    mount(m, chain -> {
                        Object result = chain.proceed();
                        // ROM 自带源也可能返回“纯音乐，请欣赏”这种占位词
                        if (LyricSourceProxy.shouldHideInstrumental(result)) {
                            log(Log.DEBUG, TAG, "source(" + type.getSimpleName() + "): 纯音乐，不出词", null);
                            return LyricSourceProxy.blankForRom();
                        }
                        if (LyricSourceProxy.resultHasWords(result)) return result;

                        List<?> args = chain.getArgs();
                        Object track = args != null && !args.isEmpty() ? args.get(0) : null;
                        Object ours = LyricSourceProxy.fetchFor(track, enhanced);
                        if (ours != null) {
                            if (Logs.isDebug()) {
                                log(Log.DEBUG, TAG, "source(" + type.getSimpleName() + ")"
                                        + (enhanced ? "#fetchEnhanced" : "#fetch")
                                        + ": 无逐字，用我们的结果替换", null);
                            }
                            return ours;
                        }
                        return result;
                    });
                    count++;
                }
                log(Log.INFO, TAG, "hooked " + name + " (" + count + ")", null);
            } catch (Throwable t) {
                log(Log.WARN, TAG, "hook source failed: " + name, t);
            }
        }
    }

    /** 当前媒体控制器：优先 ROM 字段，找不到时在本对象里找一个非空的 MediaController。 */
    private static Object currentMediaController(Object self) {
        Object mc = readField(self, "mCurrentMediaController");
        if (mc instanceof android.media.session.MediaController) return mc;
        if (self == null) return null;
        for (Class<?> c = self.getClass(); c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                try {
                    if (!android.media.session.MediaController.class.isAssignableFrom(f.getType())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object v = f.get(self);
                    if (v instanceof android.media.session.MediaController) return v;
                } catch (Throwable ignored) {
                    // 继续找下一个字段
                }
            }
        }
        return null;
    }

    /**
     * 修另一个 ROM 显示 bug：逐字（word timing）模式下的长句不会滚，右边一截直接被裁掉。
     *
     * LyricTextView#onDraw 分两条路：有 mWordTiming 就走卡拉OK 自绘（固定 x 画「底字 45%
     * 透明度 + 已唱前缀高亮」），没逐字才走 ROM 自己的跑马灯（mOffset 每帧减 mScrollSpeed）。
     * 而 LyricViewController#setWordTiming 每 250ms 刷新一次都会把 mStopped 置 true 并移掉
     * mStartScrollRunnable，所以逐字模式下永远没有滚动。
     *
     * 这里不去改它的绘制：只在 onDraw 外套一层 canvas.translate(dx, 0)，让自绘的
     * 「底字 + 高亮前缀」整体平移；dx 由 {@link LyricScroll} 按 ROM 跑马灯的节奏算出来，
     * 滚动期间自己排重绘（ROM 只每 250ms 刷一次，不自驱会很卡）。
     */
    private void hookWordScroll(ClassLoader cl) {
        try {
            Class<?> type = Class.forName(CLS_LYRIC_TEXT_VIEW, false, cl);
            Method onDraw = type.getDeclaredMethod("onDraw", Canvas.class);

            mount(onDraw, chain -> {
                List<?> args = chain.getArgs();
                Object self = chain.getThisObject();
                if (!(self instanceof View)) return chain.proceed();
                if (args == null || args.isEmpty() || !(args.get(0) instanceof Canvas)) {
                    return chain.proceed();
                }

                View view = (View) self;
                Canvas canvas = (Canvas) args.get(0);

                // 外观层：自定义字体 / 字重 / 整行切换动画（缓存命中时几乎没开销）
                try {
                    LyricStyle.install(view);
                } catch (Throwable ignored) {
                    // 外观失败不影响歌词
                }

                // 这里在 onDraw 里跑，出任何岔子都不能拖累 SystemUI 绘制
                LyricScroll.Scroll scroll;
                try {
                    scroll = LyricScroll.prepare(view);
                } catch (Throwable ignored) {
                    scroll = null;
                }

                Object result;
                float dx = (scroll == null) ? 0f : scroll.dx;
                if (dx == 0f) {
                    result = safeProceed(chain);   // 短句/无逐字：ROM 原生逻辑
                } else {
                    canvas.save();
                    canvas.translate(dx, 0f);
                    try {
                        result = safeProceed(chain);
                    } finally {
                        canvas.restore();
                    }
                }

                // 未高亮文字颜色：先铺整行，再让逐字高亮盖住已唱部分
                try {
                    LyricStyle.drawBaseText(canvas, view);
                } catch (Throwable ignored) {
                    // 染色失败就保持 ROM 原样
                }

                // 逐字高亮：画在 ROM 的「底字 + 已唱前缀」上，坐标系跟滚动平移一致
                try {
                    if (dx != 0f) {
                        canvas.save();
                        canvas.translate(dx, 0f);
                    }
                    try {
                        LyricStyle.drawHighlight(canvas, view);
                    } finally {
                        if (dx != 0f) canvas.restore();
                    }
                } catch (Throwable ignored) {
                    // 染色失败就保持 ROM 原样
                }

                if (scroll != null && scroll.delayMs > 0) {
                    view.postInvalidateDelayed(scroll.delayMs);
                }
                return result;
            });

            log(Log.INFO, TAG, "hooked " + CLS_LYRIC_TEXT_VIEW + "#onDraw (长句滚动)", null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "hook LyricTextView failed", t);
        }
    }

    private static volatile long sLastDrawErrorAt;

    /**
     * ROM 的 onDraw 自己也可能抛异常（例如逐字列表被清成 null 时 draw 还在跑）。
     * 这时把这一帧吞掉、打一条限频日志，比让 SystemUI 整个崩掉强；
     * 下一次换歌词 ROM 会重新塞好数据，画面自然恢复。
     */
    private static Object safeProceed(XposedInterface.Chain chain) {
        try {
            return chain.proceed();
        } catch (Throwable t) {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - sLastDrawErrorAt > 5000L) {
                sLastDrawErrorAt = now;
                Logs.logw("ROM onDraw 抛异常，跳过这一帧", t);
            }
            return null;
        }
    }

    /** 配置保存后延迟合并一次，避免连续开关触发多次重新取词 */
    private static void requestConfRefresh() {
        LyricFetcher.clearCache();
        sConfHandler.removeCallbacks(sConfRefresh);
        sConfHandler.postDelayed(sConfRefresh, 220L);
    }

    /**
     * 用当前 controller 重新走一遍取词。
     * 优先 updateCurrentSession()；拿不到就退到 selectActiveSession()。
     */
    private static void refreshCurrentLyrics() {
        Object controller = sController != null ? sController.get() : null;
        if (controller == null) return;

        Method update = findMethod(controller, "updateCurrentSession");
        if (update == null) update = findMethod(controller, "selectActiveSession");
        if (update == null) {
            Logs.w("config changed, no refresh method on LyricViewController");
            return;
        }
        try {
            update.setAccessible(true);
            update.invoke(controller);
            Logs.d("config changed, refreshed current lyrics");
        } catch (Throwable t) {
            Logs.logw("refresh current lyrics failed", t);
        }
    }

    /**
     * 修 SystemUI 自己的一个 bug：换歌后上一首的翻译会留在状态栏上。
     *
     * LyricViewController#stopLyric() 的顺序是：
     *     mCurrentLyricText = null;
     *     mCurrentTranslatedText = null;
     *     setTextForAllHolders(null, null, null, 0);
     *
     * 而 setTextForAllHolders 是靠 TextUtils.equals(旧缓存值, 新值) 来决定要不要刷新的，
     * null 和 null 相等，于是这次「清空」实际什么都没做。
     *
     * 主歌词视图后面一定会被新歌的歌词覆盖，看不出异常；翻译副标题
     * （LyricViewHolder#mSubtitleTextSwitcher）却再没人碰它。下一首没翻译时
     * Cue.translatedText 依旧是 null，又是 equals(null, null) 跳过刷新，
     * 于是上一首的翻译就一直挂在那里。
     *
     * 所以这里在 stopLyric 之后，按 ROM 自己 setSubtitle(空) 的做法把副标题清一遍。
     * 注意必须在 proceed 之后做：ROM 的方法是先置 null 再刷新的。
     */
    private void hookStopLyric(ClassLoader cl) {
        try {
            Class<?> controller = Class.forName(CLS_CONTROLLER, false, cl);
            Method stop = controller.getDeclaredMethod("stopLyric");

            mount(stop, chain -> {
                Object result = chain.proceed();
                Object self = chain.getThisObject();
                sController = new java.lang.ref.WeakReference<>(self);
                clearSubtitle(readField(self, "mOverlayLyricViewHolder"));
                clearSubtitle(readField(self, "mInlineLyricViewHolder"));
                return result;
            });

            log(Log.INFO, TAG, "hooked " + CLS_CONTROLLER + "#stopLyric", null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "hook stopLyric failed", t);
        }
    }

    /**
     * 复刻 setSubtitle(holder, 空) 并顺手把 TextSwitcher 的缓冲视图也清掉。
     * TextSwitcher 里有两层 TextView（current / next），只清 current 的话，
     * 下次 setText 动画会把残留的旧译文翻上来。
     */
    /** 翻译副标题独立颜色：脚本 translation_* 输出。 */
    private static void styleSubtitle(Object holder) {
        Object switcher = readField(holder, "mSubtitleTextSwitcher");
        if (!(switcher instanceof TextSwitcher)) return;
        try {
            TextSwitcher ts = (TextSwitcher) switcher;
            LyricStyle.styleSubtitleText(ts.getCurrentView());
            LyricStyle.styleSubtitleText(ts.getNextView());
        } catch (Throwable ignored) {
            // 翻译着色失败不影响显示
        }
    }

    private void clearSubtitle(Object holder) {
        Object switcher = readField(holder, "mSubtitleTextSwitcher");
        if (!(switcher instanceof TextSwitcher)) return;
        try {
            TextSwitcher ts = (TextSwitcher) switcher;

            // 清之前先看看里面到底有没有东西（getText 和自绘字段 mText 都算）
            String before = subtitleText(ts.getCurrentView());
            if (Texts.isEmpty(before)) before = subtitleText(ts.getNextView());

            silence(ts.getCurrentView());
            silence(ts.getNextView());
            ts.setVisibility(View.GONE);

            // 只在意「真的擦掉了东西」的时候打日志，平时不吵
            if (!Texts.isEmpty(before) && Logs.isDebug()) {
                log(Log.DEBUG, TAG, "cleared subtitle: '" + brief(before) + "'", null);
            }
        } catch (Throwable t) {
            log(Log.WARN, TAG, "clear subtitle failed", t);
        }
    }

    /** 读一个副标题 view 当前“看得见的内容”：getText + LyricTextView 的自绘 mText */
    private static String subtitleText(View v) {
        if (!(v instanceof TextView)) return null;
        CharSequence t = ((TextView) v).getText();
        String text = t == null ? null : t.toString().trim();
        Object mText = readField(v, "mText");
        if (mText instanceof String && !((String) mText).trim().isEmpty()) {
            return (String) mText;
        }
        return text;
    }

    /**
     * 把一个 LyricTextView 真正清空。
     * 它是自定义 View，onDraw 里是自己画的，用的是它自己的 mText / mOffset，
     * 所以光 setText("") 不一定够，这几个字段一并抹掉。
     */
    private void silence(View v) {
        if (!(v instanceof TextView)) return;
        TextView tv = (TextView) v;
        tv.setText("");
        writeField(v, "mText", "");      // LyricTextView#mText
        writeField(v, "mOffset", 0);      // LyricTextView#mOffset
        // ROM 的 onDraw 会直接对 mWordTiming 调 isEmpty()，清成 null 下一帧就抛 NPE。
        writeField(v, "mWordTiming", java.util.Collections.emptyList());
    }

    /**
     * 沿继承链找字段。
     *
     * 注意：实例的真实类型往往是子类（如 HomeStatusBarViewBinderImpl$LyricController），
     * 而 mOverlayLyricViewHolder / mCurrentTranslatedText 都声明在父类 LyricViewController 上，
     * 只用 getClass().getDeclaredField() 会全部拿不到 → 所有读写静默失败。
     */
    private static Field findField(Object target, String name) {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (Throwable ignored) {
                // 没有得到就继续往父类找
            }
        }
        return null;
    }

    /** 反射读一个字段（holder / controller 都是 SystemUI 的类，不能用强类型） */
    private static Object readField(Object target, String name) {
        if (target == null) return null;
        try {
            Field f = findField(target, name);
            if (f == null) return null;
            f.setAccessible(true);
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 兜死「上一首翻译残影」。
     *
     * LyricViewController#setTextForAllHolders 是用
     *     TextUtils.equals(旧缓存, 新值)
     * 来决定要不要刷新的，而 stopLyric() 会把 mCurrentTranslatedText 置 null。
     * 于是下一首没翻译时：equals(null, null) 为 true → 副标题直接跳过刷新
     * → 屏幕上留的还是上一首的翻译（主歌词因为必定不同所以看不出问题）。
     *
     * 这里在调用前把缓存字段改成空串（非 null），让 equals("", null) 为 false，
     * 内部的 setSubtitle(holder, null) 就会老老实实把副标题清空 + 隐藏。
     */
    private void hookHolderText(ClassLoader cl) {
        try {
            Class<?> controller = Class.forName(CLS_CONTROLLER, false, cl);

            Method setter = null;
            for (Method m : controller.getDeclaredMethods()) {
                if (m.getName().equals("setTextForAllHolders") && m.getParameterCount() == 4) {
                    setter = m;
                    break;
                }
            }
            if (setter == null) {
                log(Log.WARN, TAG, "setTextForAllHolders not found", null);
                return;
            }

            mount(setter, chain -> {
                List<?> args = chain.getArgs();
                Object text = args != null && args.size() > 0 ? args.get(0) : null;
                Object translated = args != null && args.size() > 1 ? args.get(1) : null;
                Object self = chain.getThisObject();
                sController = new java.lang.ref.WeakReference<>(self);

                // 顺手把 SystemUI 的 Context 递过去：配置就是靠它走 provider 读的
                Object ctx = readField(self, "mContext");
                if (ctx instanceof Context) {
                    Conf.setContext((Context) ctx);
                    Object mediaController = currentMediaController(self);
                    if (mediaController != null) {
                        CoverMonet.updateIfNeeded((Context) ctx, mediaController);
                    }
                }

                boolean noTranslation = translated == null
                        || translated.toString().trim().isEmpty();

                if (Logs.isDebug()) {
                    log(Log.DEBUG, TAG, "holder: lyric=" + brief(text)
                            + " | tl=" + brief(translated), null);
                }

                // ① 让 ROM 内部 equals(旧值, 新值) 判不出相等，逼它走清空分支
                if (noTranslation) {
                    writeField(self, "mCurrentTranslatedText", "");
                }

                Object result = chain.proceed();

                if (Logs.isDebug()) {
                    maybeDumpContainer(self);
                }

                // 最终兑底：屏幕上的 mCurrentLyrics 没逐字就换成我们的
                maybeInjectWordTiming(self);

                // ② 这一行没翻译 & 机翻也没给出来 → 干脆不显示（hide_empty_translation）
                if (noTranslation && Conf.bool(ConfKeys.HIDE_EMPTY_TRANSLATION, true)) {
                    clearSubtitle(readField(self, "mOverlayLyricViewHolder"));
                    clearSubtitle(readField(self, "mInlineLyricViewHolder"));
                }
                return result;
            });

            log(Log.INFO, TAG, "hooked " + CLS_CONTROLLER + "#setTextForAllHolders", null);

            // 核弹开关：想看看到底是不是这行字在作怪时用
            // hide_translation_always=true → setSubtitle 永远收到 null，任何翻译都不显示
            Method subtitle = null;
            for (Method m : controller.getDeclaredMethods()) {
                if (m.getName().equals("setSubtitle") && m.getParameterCount() == 2) {
                    subtitle = m;
                    break;
                }
            }
            if (subtitle != null) {
                mount(subtitle, chain -> {
                    List<?> args = chain.getArgs();
                    Object holder = args != null && !args.isEmpty() ? args.get(0) : null;
                    Object result;
                    if (!Conf.bool(ConfKeys.HIDE_TRANSLATION_ALWAYS, false)) {
                        result = chain.proceed();
                    } else if (args != null && args.size() >= 2) {
                        result = chain.proceed(new Object[]{args.get(0), null});
                    } else {
                        result = chain.proceed();
                    }
                    if (holder != null) styleSubtitle(holder);
                    return result;
                });
                log(Log.INFO, TAG, "hooked " + CLS_CONTROLLER + "#setSubtitle", null);
            }
        } catch (Throwable t) {
            log(Log.WARN, TAG, "hook setTextForAllHolders failed", t);
        }
    }

    private static long sLastDumpAt;

    /** 每 5 秒最多 dump 一次视图树，用来看清“那行字”到底是哪个控件 */
    private void maybeDumpContainer(Object self) {
        long now = System.currentTimeMillis();
        if (now - sLastDumpAt < 5000L) return;
        sLastDumpAt = now;

        Object overlay = readField(self, "mOverlayLyricViewHolder");
        Object inline = readField(self, "mInlineLyricViewHolder");
        dumpHolder("overlay", overlay);
        if (inline != overlay) dumpHolder("inline", inline);
    }

    private void dumpHolder(String tag, Object holder) {
        Object container = readField(holder, "mLyricContainer");
        if (!(container instanceof View)) {
            log(Log.WARN, TAG, "tree(" + tag + "): 拿不到 container（holder=" + holder + "）", null);
            return;
        }
        StringBuilder sb = new StringBuilder();
        dumpView((View) container, sb, 0, 4);
        log(Log.DEBUG, TAG, "tree(" + tag + "):" + sb, null);
    }

    private void dumpView(View v, StringBuilder sb, int depth, int maxDepth) {
        sb.append('\n');
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(v.getClass().getSimpleName())
                .append(" 0x").append(Integer.toHexString(v.getId()))
                .append(" vis=").append(v.getVisibility())
                .append(" h=").append(v.getHeight());

        if (v instanceof TextView) {
            sb.append(" text='").append(brief(((TextView) v).getText())).append('\'');
            Object mText = readField(v, "mText");
            if (mText instanceof String && !((String) mText).isEmpty()) {
                sb.append(" mText='").append(brief(mText)).append('\'');
            }
        }

        if (depth >= maxDepth || !(v instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) v;
        for (int i = 0; i < group.getChildCount(); i++) {
            dumpView(group.getChildAt(i), sb, depth + 1, maxDepth);
        }
    }

    private static String sInjectedKey;
    private static volatile boolean sInjecting;
    private static long sLastAttemptAt;

    /**
     * 最后一道兑底：ROM 显示用的就是 mCurrentLyrics，这里发现它没逐字，
     * 就按当前媒体会话的曲名去问一次我们的源（netease / lrclib / kugou…），
     * 拿到带 yrc 的 Lyrics 后替换 mCurrentLyrics 并让 ROM 重绘。
     */
    private void maybeInjectWordTiming(Object self) {
        if (self == null) return;
        if (!Conf.bool(ConfKeys.AUTO_WORD_TIMING, true)) return;

        Object lyrics = readField(self, "mCurrentLyrics");
        if (lyrics == null || LyricSourceProxy.resultHasWords(lyrics)) return;

        Object mc = readField(self, "mCurrentMediaController");
        if (mc == null) return;

        // 白名单：只给指定 App 注入（避免把 B 站视频标题当歌名）
        String pkg = callString(mc, "getPackageName");
        if (!Texts.pkgAllowed(pkg)) {
            if (Logs.isDebug()) {
                log(Log.DEBUG, TAG, "inject 跳过（不在白名单）: pkg=" + pkg, null);
            }
            return;
        }

        String title = metaString(mc, "android.media.metadata.TITLE");
        String artist = metaString(mc, "android.media.metadata.ARTIST");
        long dur = metaLong(mc, "android.media.metadata.DURATION");
        if (Texts.isEmpty(title)) return;

        final String key = title + "|" + artist + "|" + dur;
        if (key.equals(sInjectedKey) || sInjecting) return;

        // 注意：这里不写 sInjectedKey —— 换歌瞬间 mCurrentLyrics 可能还是 null，
        // 写了就会“一次失败，整首都不再试”。成功之后才记下。
        long now = System.currentTimeMillis();
        if (now - sLastAttemptAt < 1500L) return;
        sLastAttemptAt = now;
        sInjecting = true;

        final String fTitle = title;
        final String fArtist = artist;
        final long fDur = dur;
        final Object ctrl = self;

        new Thread(() -> {
            try {
                Object base = readField(ctrl, "mCurrentLyrics");
                Object target = null;

                // ① 先做“估算逐字”：纯本地、毫秒级，不会把歌词拖慢
                if (Conf.bool("estimate_word_timing", true)) {
                    target = LyricSourceProxy.estimateWords(base);
                    if (target != null) {
                        log(Log.DEBUG, TAG, "inject: 估算逐字（本地即时） (" + fTitle + ")", null);
                    }
                }

                // ② 想要真逐字再联网（默关闭，避免显示慢）
                if (Conf.bool("prefer_network_word_timing", false)) {
                    String yrc = LyricFetcher.wordTimingOnly(fTitle, fArtist, fDur, null);
                    if (!Texts.isEmpty(yrc)) {
                        Object merged = LyricSourceProxy.mergeWords(base, yrc);
                        if (merged != null) target = merged;
                    }
                }

                if (target == null) {
                    // 不记 key，下一行刷新会（限速 1.5s 后）再试一次
                    log(Log.DEBUG, TAG, "inject: 暂时没有逐字，稍后重试 (" + fTitle + ")", null);
                    return;
                }

                final Object merged = target;
                Runnable apply = () -> {
                    try {
                        writeField(ctrl, "mCurrentLyrics", merged);
                        Method update = findMethod(ctrl, "updateDisplayedLyric");
                        if (update != null) update.invoke(ctrl);
                        sInjectedKey = key;
                        log(Log.INFO, TAG, "inject: 已注入逐字 (" + fTitle + ")", null);
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "inject apply failed", t);
                    }
                };

                Object handler = readField(ctrl, "mHandler");
                if (handler instanceof Handler) {
                    ((Handler) handler).post(apply);
                } else {
                    apply.run();
                }
            } catch (Throwable t) {
                log(Log.WARN, TAG, "inject failed", t);
            } finally {
                sInjecting = false;
            }
        }, "LyricPatch-inject").start();
    }

    private static String callString(Object target, String method) {
        try {
            Method m = findMethod(target, method);
            if (m == null) return null;
            Object v = m.invoke(target);
            return v instanceof String ? (String) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String metaString(Object controller, String metaKey) {
        try {
            Method getMd = findMethod(controller, "getMetadata");
            if (getMd == null) return null;
            Object md = getMd.invoke(controller);
            if (md == null) return null;
            Object v = md.getClass().getMethod("getString", String.class).invoke(md, metaKey);
            return v instanceof String ? (String) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static long metaLong(Object controller, String metaKey) {
        try {
            Method getMd = findMethod(controller, "getMetadata");
            if (getMd == null) return 0L;
            Object md = getMd.invoke(controller);
            if (md == null) return 0L;
            Object v = md.getClass().getMethod("getLong", String.class).invoke(md, metaKey);
            return v instanceof Number ? ((Number) v).longValue() : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    private static Method findMethod(Object target, String name) {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
                // 继续往父类找
            }
        }
        return null;
    }

    /** 日志里只留前 16 个字符，避免刷屏 */
    private static String brief(Object o) {
        if (o == null) return "null";
        String s = o.toString().replace('\n', ' ');
        return s.length() <= 16 ? s : s.substring(0, 16) + "…";
    }

    private static void writeField(Object target, String name, Object value) {
        if (target == null) return;
        try {
            Field f = findField(target, name);
            if (f == null) return;
            f.setAccessible(true);
            f.set(target, value);
        } catch (Throwable ignored) {
            // 改不了就算了，最多保留旧行为
        }
    }

    /**
     * ROM 的「显示翻译」走 LyricTranslator.apply()：逐行先机翻，只有机翻这一行返回空、
     * 且目标语言是中文时，才回退用 Cue.translatedText（也就是我们给的网易云/QQ 翻译）。
     * 所以配了 translation_providers 却看不到效果，就是因为机翻把它盖住了。
     *
     * 一份配置（lyricpatch.json，热读，改完下次取词生效）：
     *   machine_translation=auto     ROM 原行为：机翻优先
     *   machine_translation=source   源里有翻译就用源里的，一行都没有才机翻兜底
     *   machine_translation=off      永不机翻（源没翻译的歌第二行就是空白）
     * 老键 prefer_source_translation / disable_machine_translation 仍兼容，等价 source / off。
     *
     * 只影响「第二行显示什么」，取词逻辑不变；默认 source（源优先）。
     */
    private void hookTranslator(ClassLoader cl) {
        try {
            Class<?> translator = Class.forName(CLS_TRANSLATOR, false, cl);

            // 不硬写参数类型（Context / Lyrics 都是 SystemUI 侧的），按名字+参数个数找
            Method apply = null;
            for (Method m : translator.getDeclaredMethods()) {
                if (m.getName().equals("apply") && m.getParameterCount() == 5) {
                    apply = m;
                    break;
                }
            }
            if (apply == null) {
                log(Log.WARN, TAG, "LyricTranslator#apply not found", null);
                return;
            }

            final Method target = apply;
            mount(target, chain -> {
                // 用 getArgs() 而不是 getArg(int)：不同框架版本这两个方法的可用性不一样
                List<?> args = chain.getArgs();
                Object lyrics = args != null && args.size() > 2 ? args.get(2) : null;
                if (lyrics == null) return chain.proceed();

                String mode = machineMode();
                if (MODE_AUTO.equals(mode)) return chain.proceed();

                int n = countTranslations(lyrics);
                int total = cueCount(lyrics);

                if (MODE_OFF.equals(mode)) {
                    // 彻底不机翻：源里没翻译就是没翻译
                    log(Log.DEBUG, TAG, "machine translation off, sourceTranslations="
                            + n + "/" + total, null);
                    return lyrics;
                }

                // MODE_SOURCE：源翻译够多才用它；只有零星几行就让 ROM 机翻兜底
                if (n > 0) {
                    int need = Math.max(1, (total + 2) / 3);   // 至少盖住 1/3 才值得跳机翻
                    if (n >= need) {
                        log(Log.DEBUG, TAG, "use source translation, skip machine translation: "
                                + n + "/" + total, null);
                        return lyrics;
                    }
                    log(Log.DEBUG, TAG, "source translation too sparse (" + n + "/" + total
                            + "), fallback to machine translation", null);
                }
                log(Log.DEBUG, TAG, "no source translation, fallback to machine translation", null);
                return chain.proceed();
            });

            log(Log.INFO, TAG, "hooked " + CLS_TRANSLATOR + "#apply", null);
        } catch (Throwable t) {
            log(Log.WARN, TAG, "hook LyricTranslator failed", t);
        }
    }

    /** 机翻策略：auto（ROM 原行为）/ source（源翻译优先，没有才机翻）/ off（永不机翻） */
    private static final String MODE_AUTO = "auto";
    private static final String MODE_SOURCE = "source";
    private static final String MODE_OFF = "off";

    private static String machineMode() {
        // 兼容 2.1 那两个布尔开关
        if (Conf.bool("prefer_source_translation", false)) return MODE_SOURCE;
        if (Conf.bool("disable_machine_translation", false)) return MODE_OFF;

        String mode = Conf.get(ConfKeys.MACHINE_TRANSLATION, MODE_SOURCE).toLowerCase(Locale.ROOT);
        if (MODE_SOURCE.equals(mode)) return MODE_SOURCE;
        if (MODE_OFF.equals(mode)) return MODE_OFF;
        return MODE_AUTO;
    }

    /** 源里已经带了几行翻译（Cue#translatedText 非空的行数） */
    private static int countTranslations(Object lyrics) {
        Object cues = readField(lyrics, "mCues");
        if (!(cues instanceof Map)) return 0;
        int n = 0;
        try {
            for (Object cue : ((Map<?, ?>) cues).values()) {
                Object t = readField(cue, "translatedText");
                if (t instanceof CharSequence && t.toString().trim().length() > 0) n++;
            }
        } catch (Throwable ignored) {
            // 读不到就当没有
        }
        return n;
    }

    private static int cueCount(Object lyrics) {
        Object cues = readField(lyrics, "mCues");
        return cues instanceof Map ? ((Map<?, ?>) cues).size() : 0;
    }

}
