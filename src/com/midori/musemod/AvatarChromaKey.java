package com.midori.musemod;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class AvatarChromaKey {
    private static final String AVATAR_KT = "com.facebook.aura.status.view.HatchAnimatedBotAvatarKt";
    private static final String MODIFIER_EXT_KT = "com.facebook.aura.vds.compose.ext.ModifierExtKt";
    private static final String BLUR_CONFIG = "com.facebook.aura.vds.compose.ext.BlurConfig";
    private static final String FUNCTION0 = "kotlin.jvm.functions.Function0";
    private static final String RESTING_SURFACE_KT = "com.facebook.aura.status.view.AvatarRestingSurfaceKt";
    // The backdrop is solid black in dark mode and white in light mode. The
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
    private static final ThreadLocal<Boolean> keying = new ThreadLocal<>();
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
            for (Method m : XposedHelpers.findClass(MODIFIER_EXT_KT, cl).getDeclaredMethods()) {
                if (m.getName().equals("contentBlur") && m.getParameterTypes().length == 2) contentBlur = m;
            }
            if (contentBlur == null) throw new NoSuchMethodException(MODIFIER_EXT_KT + ".contentBlur");
            // contentBlur also paints the config color over the content; the
            // default is 30% black, so use a transparent one.
            Object config = XposedHelpers.findClass(BLUR_CONFIG, cl)
                .getConstructor(float.class, long.class).newInstance(25f, 0L);
            Object marker = Proxy.newProxyInstance(cl, new Class<?>[] {XposedHelpers.findClass(FUNCTION0, cl)},
                (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "invoke":
                            keying.set(Boolean.TRUE);
                            return config;
                        case "equals":
                            return proxy == args[0];
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        default:
                            return "MuseModAvatarKey";
                    }
                });
            Method blur = contentBlur;
            XposedBridge.hookAllMethods(XposedHelpers.findClass(AVATAR_KT, cl), "avatarMediaLayer", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (param.getResult() != null && MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) {
                        param.setResult(blur.invoke(null, param.getResult(), marker));
                    }
                }
            });
            XposedHelpers.findAndHookMethod(RenderEffect.class, "createBlurEffect",
                float.class, float.class, Shader.TileMode.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (keying.get() != Boolean.TRUE) return;
                        keying.set(Boolean.FALSE);
                        param.setResult(effect());
                    }
                });
            // A resting avatar hands its video off to a SurfaceView behind the
            // window, out of reach of any view effect. Reporting a crashy SoC
            // turns that handoff off and keeps the video on its TextureView.
            XposedHelpers.findAndHookMethod(RESTING_SURFACE_KT, cl, "isSurfaceHandoffCrashSoc", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) param.setResult(true);
                }
            });
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    activity = new WeakReference<>((Activity) param.thisObject);
                }
            });
            XposedBridge.log(MainHook.TAG + ": avatar chroma key hooks installed");
        } catch (Throwable t) {
            XposedBridge.log(MainHook.TAG + ": avatar chroma key unavailable: " + t);
        }
    }

    private static RenderEffect effect() {
        Activity a = activity.get();
        int night = a != null && (a.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES ? 1 : 0;
        if (effects[night] == null) {
            RuntimeShader shader = new RuntimeShader(SHADER);
            float key = night == 1 ? 0f : 1f;
            shader.setFloatUniform("key", key, key, key);
            effects[night] = RenderEffect.createRuntimeShaderEffect(shader, "content");
        }
        return effects[night];
    }
}
