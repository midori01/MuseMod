package com.midori.musemod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class PillText {
    private static Field status, resource, text;
    private static ComposePref hideName, hideActivity;

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_HIDE_NAME, "pillText", () -> {
            Hooks.require("pillText");
            hideName = new ComposePref("pillText", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_NAME, false));
            hideActivity = new ComposePref("pillText", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_ACTIVITY, false));
            Constructor<?> host = Hooks.constructor("pillText");
            Constructor<?> title = Hooks.constructor("pillTitle");
            Method rows = Hooks.method("pillRows");
            Class<?> model = title.getParameterTypes()[6];
            status = Hooks.findField(model, Hooks.targets.getProperty("pillStatus"));
            resource = Hooks.findField(model, Hooks.targets.getProperty("subtitleRes"));
            text = Hooks.findField(model, Hooks.targets.getProperty("subtitleText"));
            Field state = Hooks.findField(rows.getDeclaringClass(), Hooks.targets.getProperty("rowState"));
            Class<?> delegate = host.getParameterTypes()[8];
            Method value = delegate.getMethod("getValue");

            // Only the text host reads this wrapper. Avatar layout keeps Muse's original state.
            Hooks.hook(host, new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    Object hidden = param.args[8], header = param.args[15];
                    param.args[8] = Proxy.newProxyInstance(loader, new Class<?>[]{delegate}, (proxy, m, args) -> {
                        if (m.getName().equals("equals")) return proxy == args[0];
                        Object original = m.invoke(hidden, args);
                        if (!m.equals(value) || Boolean.TRUE.equals(original)
                            || !(boolean) hideName.value()) return original;
                        Object current = value.invoke(header);
                        return (resource.get(current) == null && text.get(current) == null) || hideActivity(current);
                    });
                }
            });
            Hooks.hook(title, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if ((boolean) hideName.value()) param.args[4] = "";
                }
            });
            Hooks.hook(rows, new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if (param.args[1] != null && hideActivity(state.get(param.thisObject))) param.args[1] = null;
                }
            });
        });
    }

    private static boolean hideActivity(Object model) throws ReflectiveOperationException {
        switch (((Enum<?>) status.get(model)).name()) {
            case "IDLE":
            case "CONNECTING":
            case "WAKING_UP":
            case "THINKING":
            case "USING_TOOL":
            case "WAITING_FOR_SUBAGENTS":
            case "MAKING_SOMETHING":
            case "TYPING":
            case "RESETTING":
                return (boolean) hideActivity.value();
            default:
                return false;
        }
    }
}
