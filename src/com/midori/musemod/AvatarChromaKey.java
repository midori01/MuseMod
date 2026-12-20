package com.midori.musemod;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;

final class AvatarChromaKey {
    private static final String RESTING_SURFACE_KT = "com.facebook.aura.status.view.AvatarRestingSurfaceKt";
    private static final String CALL_MEDIA_KT = "X.3N0";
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
    private static final RenderEffect[] effects = new RenderEffect[2];
    private static WeakReference<Activity> activity = new WeakReference<>(null);

    private AvatarChromaKey() {}

    // Apply the shader to the graphics layer shared by the poster and idle video.
    static void install(ClassLoader cl) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        try {
            Class<?> modifier = Hooks.findClass("X.2Uh", cl);
            Class<?> function = Hooks.findClass("kotlin.jvm.functions.Function1", cl);
            Method graphicsLayer = Hooks.findClass("X.2W1", cl).getMethod("A00", modifier, function);
            Object layer = layer(cl, function, false);
            Object callLayer = layer(cl, function, true);
            // Keep resting video on the TextureView where the shader can reach it.
            if (MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) {
                Hooks.findField(Hooks.findClass(RESTING_SURFACE_KT, cl), "A00").setBoolean(null, false);
            }
            Hooks.findAndHookMethod(Activity.class, "onResume", new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    activity = new WeakReference<>((Activity) param.thisObject);
                }
            });
            Class<?> media = Hooks.findClass(CALL_MEDIA_KT, cl);
            Hooks.hookAllMethods(media, "A02", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    if (keyCall()) {
                        // Clear the default mask bit for backdropColor.
                        param.args[47] = (int) param.args[47] & ~1;
                        param.args[51] = 0L;
                    }
                }
            });
            Hooks.hookAllMethods(media, "A00", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    if (keyCall()) {
                        param.args[0] = graphicsLayer.invoke(null, param.args[0], callLayer);
                    }
                }
            });
            // The pill gives the idle avatar and the call overlay separate modifiers.
            Class<?> pill = Hooks.findClass("X.2nM", cl);
            Field takeover = Hooks.findField(pill, "$takeover");
            Field active = Hooks.findField(pill, "$isTakeoverAvatar");
            Field visible = Hooks.findField(pill, "$isHostVisible");
            Field state = Hooks.findField(Hooks.findClass("X.2i3", cl), "A01");
            Field mediaVisible = Hooks.findField(Hooks.findClass("X.2hv", cl), "A08");
            Method alpha = Hooks.findClass("X.15S", cl).getMethod("A00", modifier, float.class);
            Hooks.hookAllMethods(pill, "invoke", new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    Object host = param.thisObject;
                    if (!MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) return;
                    param.args[0] = graphicsLayer.invoke(null, param.args[0], layer);
                    if (!active.getBoolean(host) || !visible.getBoolean(host)) return;
                    Activity a = activity.get();
                    if (a == null || a.isInPictureInPictureMode()
                        || a.getWindow().getDecorView().getWindowVisibility() != View.VISIBLE) return;
                    if ((boolean) Hooks.callMethod(mediaVisible.get(state.get(takeover.get(host))), "getValue")) {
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

    private static Object layer(ClassLoader cl, Class<?> function, boolean call) throws ReflectiveOperationException {
        Constructor<?> wrap = Hooks.findClass("X.2kT", cl).getConstructor(RenderEffect.class);
        Method setEffect = Hooks.findClass("X.2aX", cl).getMethod("Axi", Hooks.findClass("X.2Vt", cl));
        Object unit = Hooks.getStaticObjectField(Hooks.findClass("kotlin.Unit", cl), "INSTANCE");
        return Proxy.newProxyInstance(cl, new Class<?>[] {function},
            (proxy, m, args) -> {
                switch (m.getName()) {
                    case "invoke":
                        Activity a = activity.get();
                        boolean dark = !call && a != null && (a.getResources().getConfiguration().uiMode
                            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                        setEffect.invoke(args[0], wrap.newInstance(effect(dark)));
                        return unit;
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
