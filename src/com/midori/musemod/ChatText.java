package com.midori.musemod;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import io.github.libxposed.api.XposedInterface.Invoker;

final class ChatText {
    static void install(MainHook module, ClassLoader loader) {
        try {
            Hooks.require("chatText");
            ComposePref scale = new ComposePref(loader, 100, () -> MainHook.pref(SettingsActivity.KEY_CHAT_TEXT_SIZE, 100));
            Object local = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("chatLocals"), loader),
                Hooks.targets.getProperty("chatDensity"));
            Method consume = Hooks.method("chatConsume");
            Method provides = Hooks.method("chatProvides");
            Method provider = Hooks.method("chatProvider");
            Class<?> content = provider.getParameterTypes()[2];
            Constructor<?> density = Hooks.constructor("chatDensityCtor");
            Method dp = Hooks.method("chatDp");
            Method sp = Hooks.method("chatSp");
            Object unit = Hooks.getStaticObjectField(Hooks.findClass("kotlin.Unit", loader), "INSTANCE");

            // API 102 declares ORIGIN as a record, which javac --release 11 cannot link directly.
            Invoker.Type origin = (Invoker.Type) Invoker.Type.class.getField("ORIGIN").get(null);
            for (Method scope : new Method[]{Hooks.method("chatList"), Hooks.method("chatInput")}) {
                Invoker<?, Method> original = module.getInvoker(scope).setType(origin);
                Hooks.hook(scope, new Hooks.Callback() {
                    private boolean failed;

                    protected void before(Hooks.Param param) throws Throwable {
                        if (failed) return;
                        boolean dispatch = false;
                        try {
                            int percent = (int) scale.value();
                            if (percent == 100) return;
                            Object composer = param.args[0];
                            Object current = consume.invoke(composer, local);
                            Object scaled = density.newInstance(dp.invoke(current), (float) sp.invoke(current) * percent / 100f);
                            Object provided = provides.invoke(local, scaled);
                            Object receiver = param.thisObject;
                            // The provider can restart its content after this hook returns.
                            Object body = Proxy.newProxyInstance(loader, new Class<?>[]{content}, (proxy, m, args) -> {
                                switch (m.getName()) {
                                    case "invoke": return original.invoke(receiver, args[0], 1);
                                    case "equals": return proxy == args[0];
                                    case "hashCode": return System.identityHashCode(proxy);
                                    default: return "MuseModChatText";
                                }
                            });
                            dispatch = true;
                            provider.invoke(null, composer, provided, body, 0);
                            param.setResult(unit);
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            // Replaying after Compose has entered the provider would unbalance its groups.
                            if (dispatch && e instanceof InvocationTargetException) throw e.getCause();
                            failed = true;
                            Hooks.log(MainHook.TAG + ": chat text size unavailable: " + e);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Hooks.log(MainHook.TAG + ": chat text size unavailable: " + t);
        }
    }
}
