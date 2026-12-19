package com.midori.musemod;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;

final class AvatarChromaKey {
    private static final String AVATAR_KT = "com.facebook.aura.status.view.HatchAnimatedBotAvatarKt";
    private static final String MODIFIER_EXT_KT = "com.facebook.aura.vds.compose.ext.ModifierExtKt";
    private static final String BLUR_CONFIG = "com.facebook.aura.vds.compose.ext.BlurConfig";
    private static final String FUNCTION0 = "kotlin.jvm.functions.Function0";
    private static final String RESTING_SURFACE_KT = "com.facebook.aura.status.view.AvatarRestingSurfaceKt";
    private static final String CALL_MEDIA_KT = "com.facebook.aura.partners.voice.ui.HatchEmbodimentMediaKt";
    // The chat backdrop is solid black in dark mode and white in light mode. The
    // shader only reads the current pixel: keys that sampled elsewhere in the
    // layer made the whole avatar disappear.
    private static final String SHADER =
        "uniform shader content;\n" +
        "uniform half3 key;\n" +
        "half4 main(float2 p) {\n" +
        "    half4 c = content.eval(p);\n" +
        "    if (c.a <= 0.0) return c;\n" +
        "    half3 rgb = c.rgb / c.a;\n" +
        "    half3 d = abs(rgb - key);\n" +
        "    half a = smoothstep(0.02, 0.08, max(d.r, max(d.g, d.b)));\n" +
        "    rgb = clamp((rgb - key * (1.0 - a)) / max(a, 0.01), 0.0, 1.0);\n" +
        "    a *= c.a;\n" +
        "    return half4(rgb * a, a);\n" +
        "}\n";
    private static final ThreadLocal<Boolean> callLayer = new ThreadLocal<>();
    private static final RenderEffect[] effects = new RenderEffect[2];
    private static WeakReference<Activity> activity = new WeakReference<>(null);

    private AvatarChromaKey() {}

    // The chat and assistant avatars draw their poster image and idle video
    // inside the layer
    // returned by avatarMediaLayer. Muse's contentBlur adds a graphicsLayer
    // with a blur RenderEffect; swapping that blur for the key shader keys
    // poster and video together before the avatar is composited.
    static void install(ClassLoader cl) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        try {
            Method contentBlur = null;
            for (Method m : Hooks.findClass(MODIFIER_EXT_KT, cl).getDeclaredMethods()) {
                if (m.getName().equals("contentBlur") && m.getParameterTypes().length == 2) contentBlur = m;
            }
            if (contentBlur == null) throw new NoSuchMethodException(MODIFIER_EXT_KT + ".contentBlur");
            // contentBlur also paints the config color over the content; the
            // default is 30% black, so use a transparent one.
            Object config = Hooks.findClass(BLUR_CONFIG, cl)
                .getConstructor(float.class, long.class).newInstance(25f, 0L);
            Object marker = marker(cl, config, false);
            Object callMarker = marker(cl, config, true);
            Method blur = contentBlur;
            Hooks.hookAllMethods(Hooks.findClass(AVATAR_KT, cl), "avatarMediaLayer", new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) throws Throwable {
                    if (param.getResult() != null && MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) {
                        param.setResult(blur.invoke(null, param.getResult(), marker));
                    }
                }
            });
            Hooks.findAndHookMethod(RenderEffect.class, "createBlurEffect",
                float.class, float.class, Shader.TileMode.class, new Hooks.Callback() {
                    @Override
                    protected void after(Hooks.Param param) {
                        Boolean call = callLayer.get();
                        if (call == null) return;
                        callLayer.remove();
                        Activity a = activity.get();
                        param.setResult(effect(!call && a != null && (a.getResources().getConfiguration().uiMode
                            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES));
                    }
                });
            // A resting avatar hands its video off to a SurfaceView behind the
            // window, out of reach of any view effect. Reporting a crashy SoC
            // turns that handoff off and keeps the video on its TextureView.
            Hooks.findAndHookMethod(RESTING_SURFACE_KT, cl, "isSurfaceHandoffCrashSoc", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    if (MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) param.setResult(true);
                }
            });
            Hooks.findAndHookMethod(Activity.class, "onResume", new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    activity = new WeakReference<>((Activity) param.thisObject);
                }
            });
            Class<?> media = Hooks.findClass(CALL_MEDIA_KT, cl);
            Hooks.hookAllMethods(media, "HatchEmbodimentMedia-ENUXcNc", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    // The parent and media layers share backdropColor.
                    if (keyCall()) param.args[31] = 0L;
                }
            });
            Hooks.hookAllMethods(media, "embodimentMediaLayer-bw27NRU", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    if (keyCall()) {
                        param.args[0] = blur.invoke(null, param.args[0], callMarker);
                    }
                }
            });
            // The pill gives the idle avatar and the call overlay separate modifiers.
            Class<?> pill = Hooks.findClass("com.facebook.aura.status.view.HatchStatusPillKt$HatchStatusPill$6$8$5", cl);
            Field takeover = Hooks.findField(pill, "$takeover");
            Field active = Hooks.findField(pill, "$isTakeoverAvatar");
            Field visible = Hooks.findField(pill, "$isHostVisible");
            Method mediaVisible = takeover.getType().getMethod("isMediaVisible");
            Class<?> modifier = Hooks.findClass("X.47J", cl);
            Method alpha = Hooks.findClass("X.1DD", cl).getMethod("A00", modifier, float.class);
            Hooks.findAndHookMethod(pill, "invoke", modifier, "X.4aI", int.class, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    Object host = param.thisObject;
                    if (!active.getBoolean(host) || !visible.getBoolean(host)
                        || !MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) return;
                    Activity a = activity.get();
                    if (a == null || a.isInPictureInPictureMode()
                        || a.getWindow().getDecorView().getWindowVisibility() != View.VISIBLE) return;
                    if ((boolean) mediaVisible.invoke(takeover.get(host))) {
                        param.args[0] = alpha.invoke(null, param.args[0], 0f);
                    }
                }
            });
            Hooks.log(MainHook.TAG + ": avatar chroma key hooks installed");
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": avatar chroma key unavailable: " + t);
        }
    }

    // PiP keeps the white backdrop: the window shows black behind it anyway.
    private static boolean keyCall() {
        Activity a = activity.get();
        return MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false) && (a == null || !a.isInPictureInPictureMode());
    }

    private static Object marker(ClassLoader cl, Object config, boolean call) {
        return Proxy.newProxyInstance(cl, new Class<?>[] {Hooks.findClass(FUNCTION0, cl)},
            (proxy, m, args) -> {
                switch (m.getName()) {
                    case "invoke":
                        callLayer.set(call);
                        return config;
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    default:
                        return "MuseModAvatarKey";
                }
            });
    }

    // Keys out black on a dark backdrop, white otherwise.
    private static RenderEffect effect(boolean dark) {
        int i = dark ? 1 : 0;
        if (effects[i] == null) {
            RuntimeShader shader = new RuntimeShader(SHADER);
            float key = dark ? 0f : 1f;
            shader.setFloatUniform("key", key, key, key);
            effects[i] = RenderEffect.createRuntimeShaderEffect(shader, "content");
        }
        return effects[i];
    }
}
