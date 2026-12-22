package com.midori.musemod;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

// Stops prompts nobody asked for before Muse shows them. Voice onboarding, confirmations, app updates and
// cards that the agent was asked for stay.
final class Prompts {
    private static final Set<String> NUDGES = new HashSet<>(Arrays.asList("watch_app_promo", "watch_app_promo_sheet",
        "watch_app_promo_try_followup", "home_screen_widget", "home_screen_shortcut", "default_assistant", "server_promotion"));

    static void install(ClassLoader loader) {
        install("survey", () -> skip("survey", unit(loader)));
        install("rating", () -> skip("rating", unit(loader)));
        install("voicePromo", () -> skip("voicePromo", false));
        install("nudge", () -> {
            Method id = Hooks.method("nudge").getParameterTypes()[1].getMethod("getId");
            Hooks.hook(Hooks.method("nudge"), new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    if (NUDGES.contains((String) id.invoke(param.args[1])) && enabled()) param.setResult(false);
                }
            });
        });
        install("offers", () -> Hooks.hook(Hooks.constructor("offers"), new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (enabled()) param.args[1] = Collections.emptyList();
            }
        }));
    }

    private static void install(String key, Hooks.Installer body) {
        Hooks.install(SettingsActivity.KEY_HIDE_PROMPTS, key, () -> {
            Hooks.require(key);
            body.run();
        });
    }

    private static Object unit(ClassLoader loader) {
        return Hooks.getStaticObjectField(Hooks.findClass("kotlin.Unit", loader), "INSTANCE");
    }

    private static void skip(String key, Object result) throws ReflectiveOperationException {
        Hooks.hook(Hooks.method(key), new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (enabled()) param.setResult(result);
            }
        });
    }

    private static boolean enabled() {
        return MainHook.pref(SettingsActivity.KEY_HIDE_PROMPTS, false);
    }
}
