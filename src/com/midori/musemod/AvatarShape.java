package com.midori.musemod;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvatarShape {
    // Corner size in percent of the avatar. A circle has 50.
    private static final int CORNER = 22;
    private static final Pattern PERCENT = Pattern.compile("size = ([\\d.]+)%");

    private AvatarShape() {}

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_ROUNDED_AVATAR, "avatarShape", () -> {
            Hooks.require("avatar");
            Method avatar = Hooks.method("avatar");
            Method percent = Hooks.method("percentShape");
            Object circle = percent.invoke(null, 50), rounded = percent.invoke(null, CORNER);
            int shape = index("avatarShape");
            Flags flags = new Flags("avatarShapeBit");
            ComposePref enabled = new ComposePref("avatarShape", loader, () -> MainHook.pref(SettingsActivity.KEY_ROUNDED_AVATAR, false));
            Hooks.hook(avatar, new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) throws Throwable {
                    boolean on = (boolean) enabled.value();
                    Object value = flags.isDefault(param.args) ? circle : param.args[shape];
                    param.args[shape] = on && corner(value) > CORNER ? rounded : value;
                    flags.explicit(param.args);
                }
            });
        });
        // The thin ring still outlines the disc after its background is gone.
        Hooks.install(SettingsActivity.KEY_AVATAR_CHROMA_KEY, "avatarRing", () -> {
            Hooks.require("avatar");
            int ring = index("avatarRing");
            Flags flags = new Flags("avatarRingBit");
            Hooks.hook(Hooks.method("avatar"), new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    param.args[ring] = !flags.isDefault(param.args) && (boolean) param.args[ring]
                        && !MainHook.pref(SettingsActivity.KEY_AVATAR_CHROMA_KEY, false);
                    flags.explicit(param.args);
                }
            });
        });
        Hooks.install(SettingsActivity.KEY_ROUNDED_AVATAR, "askBarShape", () -> {
            Hooks.require("ask", "widgetCorner");
            ThreadLocal<Boolean> composing = new ThreadLocal<>();
            Hooks.hook(Hooks.method("row"), new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    if (MainHook.pref(SettingsActivity.KEY_ROUNDED_AVATAR, false)) composing.set(true);
                }

                @Override
                protected void after(Hooks.Param param) {
                    composing.remove();
                }
            });
            Hooks.hook(Hooks.method("widgetCorner"), new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    if (composing.get() == null) return;
                    composing.remove();
                    param.args[1] = (float) param.args[1] * CORNER / 50;
                }
            });
        });
    }

    private static int index(String key) {
        return Integer.parseInt(Hooks.targets.getProperty(key));
    }

    private static float corner(Object shape) {
        Matcher match = PERCENT.matcher(String.valueOf(shape));
        return match.find() ? Float.parseFloat(match.group(1)) : 0;
    }

    // Compose passes three bits per parameter to skip unchanged ones, and one bit for each omitted parameter.
    private static final class Flags {
        private final int bit, changed = index("avatarChanged"), defaults = index("avatarDefaults");

        Flags(String key) {
            bit = index(key);
        }

        boolean isDefault(Object[] args) {
            return ((int) args[defaults] & 1 << bit) != 0;
        }

        // Call this whether or not the option is on: the flags decide how many slots Compose uses.
        void explicit(Object[] args) {
            int word = changed + bit / 10;
            args[word] = (int) args[word] & ~(7 << bit % 10 * 3 + 1);
            args[defaults] = (int) args[defaults] & ~(1 << bit);
        }
    }
}
