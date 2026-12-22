package com.midori.musemod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

final class Upsell {
    static void install(ClassLoader loader) {
        for (String key : new String[]{"gift", "plans", "usageCta", "drawer", "statusLink", "banner", "fallback"}) {
            try {
                Hooks.require(key);
                Method method = Hooks.method(key);
                switch (key) {
                    case "gift":
                    case "plans":
                        boolean plans = key.equals("plans");
                        Field click = plans ? Hooks.findField(method.getReturnType(), Hooks.targets.getProperty("click")) : null;
                        Field variant = plans ? Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("callback"), loader),
                            Hooks.targets.getProperty("variant")) : null;
                        Hooks.hook(method, new Hooks.Callback() {
                            protected void after(Hooks.Param param) throws IllegalAccessException {
                                Object action = param.getResult();
                                if (action == null || !enabled()) return;
                                if (plans) {
                                    Object callback = click.get(action);
                                    if (!variant.getDeclaringClass().isInstance(callback)
                                        || !matches(variant.get(callback), "PLANS")) return;
                                }
                                param.setResult(null);
                            }
                        });
                        break;
                    case "usageCta":
                        Hooks.hook(method, new Hooks.Callback() {
                            protected void before(Hooks.Param param) {
                                if (matches(param.args[1], "UPGRADE") && enabled()) param.args[1] = null;
                            }
                        });
                        break;
                    default:
                        Hooks.require("size");
                        Object zero = Hooks.constructor("size").newInstance(null, 0f, 0f, 0f, 0f, false);
                        boolean link = key.equals("statusLink");
                        Field type = key.equals("banner") ? Hooks.findField(method.getParameterTypes()[2],
                            Hooks.targets.getProperty("bannerType")) : null;
                        Hooks.hook(method, new Hooks.Callback() {
                            protected void before(Hooks.Param param) throws IllegalAccessException {
                                if (link && !Targets.STATUS_LINK.equals(param.args[1])) return;
                                if (type != null && !matches(type.get(param.args[2]), "SUBSCRIPTIONS")) return;
                                if (enabled()) param.args[link ? 0 : 1] = zero;
                            }
                        });
                }
            } catch (Throwable t) {
                Hooks.log(MainHook.TAG + ": " + key + " unavailable: " + t);
            }
        }
    }

    private static boolean enabled() {
        return MainHook.pref(SettingsActivity.KEY_HIDE_UPSELL, false);
    }

    private static boolean matches(Object value, String name) {
        return value instanceof Enum && ((Enum<?>) value).name().equals(name);
    }
}
