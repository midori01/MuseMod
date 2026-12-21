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
            Hooks.hook(Activity.class.getDeclaredMethod("onResume"), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    activity = new WeakReference<>((Activity) param.thisObject);
                }
            });
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": avatar activity unavailable: " + t);
        }
        try {
            Hooks.require("graphics", "pill", "rest");
            Method graphicsLayer = Hooks.method("graphicsLayer");
            Object layer = layer(cl, false);
            Method idle = Hooks.method("idle");
            if (MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) {
                Hooks.findField(Hooks.findClass(Targets.REST, cl), Hooks.targets.getProperty("handoff")).setBoolean(null, false);
            }
            Hooks.hook(idle, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    if (MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) {
                        param.args[0] = graphicsLayer.invoke(null, param.args[0], layer);
                    }
                }
            });
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": chat avatar unavailable: " + t);
        }
        try {
            Hooks.require("graphics", "call");
            Method graphicsLayer = Hooks.method("graphicsLayer");
            Object callLayer = layer(cl, true);
            Method media = Hooks.method("media");
            Method callModifier = Hooks.method("callLayer");
            int mask = Integer.parseInt(Hooks.targets.getProperty("mask"));
            int backdrop = Integer.parseInt(Hooks.targets.getProperty("backdrop"));
            Hooks.hook(media, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    if (keyCall()) {
                        // Clear the default mask bit for backdropColor.
                        param.args[mask] = (int) param.args[mask] & ~1;
                        param.args[backdrop] = 0L;
                    }
                }
            });
            Hooks.hook(callModifier, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    if (keyCall()) {
                        param.args[0] = graphicsLayer.invoke(null, param.args[0], callLayer);
                    }
                }
            });
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": call avatar unavailable: " + t);
        }
        try {
            Hooks.require("pill", "takeover");
            // The pill gives the idle avatar and the call overlay separate modifiers.
            Method idle = Hooks.method("idle");
            Class<?> pill = idle.getDeclaringClass();
            Field takeover = Hooks.findField(pill, "$takeover");
            Field active = Hooks.findField(pill, "$isTakeoverAvatar");
            Field visible = Hooks.findField(pill, "$isHostVisible");
            Field state = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("takeover"), cl), Hooks.targets.getProperty("state"));
            Field mediaVisible = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("stateClass"), cl),
                Hooks.targets.getProperty("visible"));
            Method getValue = mediaVisible.getType().getMethod("getValue");
            Method alpha = Hooks.method("alpha");
            Hooks.hook(idle, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    Object host = param.thisObject;
                    if (!MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false)) return;
                    if (!active.getBoolean(host) || !visible.getBoolean(host)) return;
                    Activity a = activity.get();
                    if (a == null || a.isInPictureInPictureMode()
                        || a.getWindow().getDecorView().getWindowVisibility() != View.VISIBLE) return;
                    if ((boolean) getValue.invoke(mediaVisible.get(state.get(takeover.get(host))))) {
                        param.args[0] = alpha.invoke(null, param.args[0], 0f);
                    }
                }
            });
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": takeover hide unavailable: " + t);
        }
    }

    // PiP keeps the white backdrop: the window shows black behind it anyway.
    private static boolean keyCall() {
        Activity a = activity.get();
        return MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false) && (a == null || !a.isInPictureInPictureMode());
    }

    private static Object layer(ClassLoader cl, boolean call) throws ReflectiveOperationException {
        Constructor<?> wrap = Hooks.constructor("wrapper");
        Method setEffect = Hooks.method("effect");
        Object unit = Hooks.getStaticObjectField(Hooks.findClass("kotlin.Unit", cl), "INSTANCE");
        return Proxy.newProxyInstance(cl, new Class<?>[] {Hooks.findClass("kotlin.jvm.functions.Function1", cl)},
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
