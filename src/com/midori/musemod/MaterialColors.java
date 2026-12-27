package com.midori.musemod;

import android.R.color;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Build;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class MaterialColors {
    private static final int[][] IDS = {
        {color.system_neutral1_0, color.system_neutral1_10, color.system_neutral1_50,
            color.system_neutral1_100, color.system_neutral1_200, color.system_neutral1_300,
            color.system_neutral1_400, color.system_neutral1_500, color.system_neutral1_600,
            color.system_neutral1_700, color.system_neutral1_800, color.system_neutral1_900,
            color.system_neutral1_1000},
        {color.system_neutral2_0, color.system_neutral2_10, color.system_neutral2_50,
            color.system_neutral2_100, color.system_neutral2_200, color.system_neutral2_300,
            color.system_neutral2_400, color.system_neutral2_500, color.system_neutral2_600,
            color.system_neutral2_700, color.system_neutral2_800, color.system_neutral2_900,
            color.system_neutral2_1000},
        {color.system_accent1_0, color.system_accent1_10, color.system_accent1_50,
            color.system_accent1_100, color.system_accent1_200, color.system_accent1_300,
            color.system_accent1_400, color.system_accent1_500, color.system_accent1_600,
            color.system_accent1_700, color.system_accent1_800, color.system_accent1_900,
            color.system_accent1_1000},
        {color.system_accent2_100, color.system_accent2_700, color.system_accent2_900}
    };
    private static final String MATERIAL = "musemod-material";
    private static Object available, colors;
    private static Method get, set;

    private final int[][] stops;
    private final Object light, dark, theme, transcript;
    private final Object[] buttons = new Object[2], fills = new Object[2];
    private WeakReference<Object> source, result;

    private MaterialColors(int[][] stops, Object light, Object dark, Object theme, Object transcript) {
        this.stops = stops;
        this.light = light;
        this.dark = dark;
        this.theme = theme;
        this.transcript = transcript;
    }

    private static SharedPreferences local() throws ReflectiveOperationException {
        return Hooks.app().getSharedPreferences(MATERIAL, Context.MODE_PRIVATE);
    }

    static boolean enabled() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false;
        boolean setting = MainHook.pref(SettingsActivity.KEY_MATERIAL_COLORS, false);
        try {
            SharedPreferences prefs = local();
            if (prefs.getLong(SettingsActivity.KEY_MATERIAL_SET, 0) > MainHook.prefTime(SettingsActivity.KEY_MATERIAL_SET))
                return prefs.getBoolean(SettingsActivity.KEY_MATERIAL_COLORS, false);
        } catch (Throwable ignored) {
        }
        return setting;
    }

    static void select(boolean on) {
        try {
            // Stays the latest choice even if the clock was set back.
            long time = Math.max(System.currentTimeMillis(), MainHook.prefTime(SettingsActivity.KEY_MATERIAL_SET) + 1);
            local().edit().putBoolean(SettingsActivity.KEY_MATERIAL_COLORS, on)
                .putLong(SettingsActivity.KEY_MATERIAL_SET, time).apply();
            apply();
            DrawerEntry.refresh();
        } catch (ReflectiveOperationException | RuntimeException e) {
            Hooks.fail("materialPicker", e);
        }
    }

    private static void apply() throws ReflectiveOperationException {
        set.invoke(colors, enabled() ? get.invoke(available) : null);
    }

    static void install(MainHook module, ClassLoader loader) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        Hooks.install(SettingsActivity.KEY_MATERIAL_COLORS, "materialColors", () -> {
            Hooks.require("materialColors", "composePref", "chatText");
            Constructor<?> ctor = Hooks.constructor("chatTheme");
            Class<?>[] types = ctor.getParameterTypes();
            Object custom = Hooks.getStaticObjectField(types[11], Hooks.targets.getProperty("chatCustom"));
            Object unspecified = Hooks.getStaticObjectField(types[12], Hooks.targets.getProperty("chatUnspecified"));
            Copy palette = new Copy("chatPalette");
            Copy state = new Copy("chatState");
            int selected = Integer.parseInt(Hooks.targets.getProperty("chatStateIndex"));
            Class<?> locals = Hooks.findClass(Hooks.targets.getProperty("chatColorLocals"), loader);
            Object local = Hooks.getStaticObjectField(locals, Hooks.targets.getProperty("chatColorLocal"));
            String[] defaults = Hooks.targets.getProperty("materialPalettes").split(",");
            Object light = Hooks.getStaticObjectField(locals, defaults[0]);
            Object dark = Hooks.getStaticObjectField(locals, defaults[1]);
            Method collect = Hooks.method("chatCollect");
            get = collect.getReturnType().getMethod("getValue");
            Constructor<?> snapshot = Hooks.constructor("prefState");
            Object policy = Hooks.getStaticObjectField(Hooks.findClass(Hooks.targets.getProperty("prefPolicy"), loader),
                Hooks.targets.getProperty("prefPolicyField"));
            set = Hooks.method("prefSet");
            available = snapshot.newInstance(policy, null);
            colors = snapshot.newInstance(policy, null);

            // Both the root theme and nested light/dark overrides provide this local.
            Hooks.hook(Hooks.method("materialProvides"), new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    if (param.thisObject != local) return;
                    try {
                        MaterialColors current = (MaterialColors) get.invoke(colors);
                        if (current == null) return;
                        if (param.args[0] == light) param.args[0] = current.light;
                        else if (param.args[0] == dark) param.args[0] = current.dark;
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        fail(e);
                    }
                }
            });

            Hooks.install(SettingsActivity.KEY_MATERIAL_COLORS, "materialSearch", () -> {
                Hooks.require("materialSearch");
                Method pill = Hooks.method("searchPill");
                Object fill = Hooks.getStaticObjectField(pill.getDeclaringClass(), Hooks.targets.getProperty("searchFill"));
                Method consume = Hooks.method("chatConsume");
                Hooks.hook(pill, new Hooks.Callback() {
                    protected void before(Hooks.Param param) {
                        // Icons omit the fifth Kotlin argument, while SearchTextField passes the default fill explicitly.
                        int mask = (int) param.args[6], defaultFill = 1 << 4;
                        boolean icon = (mask & defaultFill) != 0;
                        if (!icon && !fill.equals(param.args[7])) return;
                        try {
                            MaterialColors current = (MaterialColors) get.invoke(colors);
                            if (current == null) return;
                            Object tinted = consume.invoke(param.args[0], local);
                            // Buttons take the secondary color, input fields stay neutral like the composer.
                            param.args[7] = icon ? (Object) packed(current.stops[3][palette.fields[0].getBoolean(tinted) ? 0 : 1])
                                : palette.fields[3].get(tinted);
                            // Clearing the default must not introduce a changed(Long) slot before remember(shape).
                            int changed = (int) param.args[5];
                            if (icon || (changed & 0x6000) != 0) param.args[5] = (changed & ~0x6000) | 0x4000;
                            if (icon) param.args[6] = mask & ~defaultFill;
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            Hooks.fail("materialSearch", e);
                        }
                    }
                });
            });

            Hooks.install(SettingsActivity.KEY_MATERIAL_COLORS, "materialButtons", () -> {
                Hooks.require("materialButtons");
                Method consume = Hooks.method("chatConsume");
                Constructor<?> boxed = types[12].getConstructor(long.class);
                Constructor<?> button = Hooks.constructor("buttonColors");
                Field value = Hooks.findField(types[12], Hooks.targets.getProperty("iconColor"));
                Class<?> icons = Hooks.findClass(Hooks.targets.getProperty("headerIcons"), loader);
                Field tint = Hooks.findField(icons, "$singleButtonTint");
                Field block = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("headerLambda"), loader),
                    Hooks.targets.getProperty("headerBlock"));
                ThreadLocal<Hooks.Param> surface = new ThreadLocal<>();
                Hooks.Callback buttons = new Hooks.Callback() {
                    protected void before(Hooks.Param param) {
                        surface.set(param);
                    }

                    protected void after(Hooks.Param param) {
                        surface.remove();
                    }
                };
                Hooks.hook(Hooks.method("iconSurface"), buttons);
                Hooks.hook(Hooks.method("elevatedPill"), buttons);
                Hooks.hook(Hooks.method("elevatedColors"), new Hooks.Callback() {
                    protected void after(Hooks.Param param) {
                        Hooks.Param outer = surface.get();
                        if (outer == null || outer.args[0] != param.args[0]) return;
                        surface.remove();
                        try {
                            // The fourth argument is an optional icon tint or the pill's content lambda.
                            Object arg = outer.args[3];
                            if (block.getDeclaringClass().isInstance(arg)) {
                                Object content = block.get(arg);
                                if (!icons.isInstance(content)) return;
                                arg = tint.get(content);
                            } else if (arg != null && !types[12].isInstance(arg)) return;
                            MaterialColors current = (MaterialColors) get.invoke(colors);
                            if (current == null) return;
                            Object tinted = consume.invoke(param.args[0], local);
                            if (arg != null && value.getLong(arg) != palette.fields[7].getLong(tinted)) return;
                            if (tinted != current.light && tinted != current.dark) return;
                            int mode = tinted == current.light ? 0 : 1;
                            if (current.buttons[mode] == null) {
                                // The border takes the fill color, like the borderless side panel buttons.
                                long secondary = packed(current.stops[3][mode]);
                                current.buttons[mode] = button.newInstance(secondary, secondary);
                            }
                            param.setResult(current.buttons[mode]);
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            Hooks.fail("materialButtons", e);
                        }
                    }
                });

                // Connections and the collaborator picker use link as a fill with a card-colored icon.
                Hooks.hook(Hooks.method("linkButton"), new Hooks.Callback() {
                    protected void before(Hooks.Param param) {
                        if (param.args[3] == null || param.args[4] == null) return;
                        try {
                            MaterialColors current = (MaterialColors) get.invoke(colors);
                            if (current == null) return;
                            Object tinted = consume.invoke(param.args[1], local);
                            if (tinted != current.light && tinted != current.dark) return;
                            if (value.getLong(param.args[3]) != palette.fields[11].getLong(tinted)
                                || value.getLong(param.args[4]) != palette.fields[6].getLong(tinted)) return;
                            int mode = tinted == current.light ? 0 : 1;
                            if (current.fills[mode] == null) current.fills[mode] = boxed.newInstance(palette.fields[21].get(tinted));
                            param.args[3] = current.fills[mode];
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            Hooks.fail("materialButtons", e);
                        }
                    }
                });
            });

            // Only substitute the display state. The identity provider keeps the real theme.
            ThreadLocal<Boolean> collecting = new ThreadLocal<>();
            Hooks.Callback content = new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    collecting.set(true);
                }

                protected void after(Hooks.Param param) {
                    collecting.remove();
                }
            };
            Hooks.hook(Hooks.method("chatContent"), content);
            Hooks.hook(Hooks.method("assistContent"), content);
            Hooks.hook(Hooks.method("transcriptContent"), content);
            Hooks.hook(collect, new Hooks.Callback() {
                protected void after(Hooks.Param param) {
                    if (collecting.get() == null) return;
                    try {
                        MaterialColors current = (MaterialColors) get.invoke(colors);
                        if (current == null) {
                            collecting.remove();
                            return;
                        }
                        Object value = get.invoke(param.getResult());
                        if (ctor.getDeclaringClass().isInstance(value)) {
                            param.setResult(current.transcript);
                        } else if (state.ctor.getDeclaringClass().isInstance(value)) {
                            Object copy = current.source != null && current.source.get() == value ? current.result.get() : null;
                            if (copy == null) {
                                Object[] args = state.read(value);
                                args[selected] = current.theme;
                                copy = snapshot.newInstance(policy, state.ctor.newInstance(args));
                                current.source = new WeakReference<>(value);
                                current.result = new WeakReference<>(copy);
                            }
                            param.setResult(copy);
                        } else return;
                        collecting.remove();
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        fail(e);
                    }
                }
            });

            // Publish only after all hooks and both palettes are ready.
            Hooks.hook(Activity.class.getDeclaredMethod("onResume"), new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    Activity a = (Activity) param.thisObject;
                    try {
                        MaterialColors current = (MaterialColors) get.invoke(available);
                        int[][] stops = new int[IDS.length][];
                        for (int i = 0; i < IDS.length; i++) {
                            stops[i] = new int[IDS[i].length];
                            for (int j = 0; j < IDS[i].length; j++) stops[i][j] = a.getColor(IDS[i][j]);
                        }
                        // neutral2 alone is too vivid for whole pages in expressive palettes.
                        for (int j = 0; j < stops[1].length; j++) stops[1][j] = mix(stops[0][j], stops[1][j], 0.5);
                        if (current == null || !Arrays.deepEquals(current.stops, stops)) {
                            int[] neutral = stops[0], raised = stops[1], secondary = stops[3];
                            Object theme = ctor.newInstance(packed(neutral[1]), packed(neutral[11]),
                                packed(secondary[0]), packed(secondary[1]), packed(raised[3]), packed(raised[10]),
                                packed(secondary[2]), packed(secondary[0]), packed(neutral[11]), packed(neutral[3]),
                                unspecified, custom, null, null, null, null);
                            set.invoke(available, new MaterialColors(stops, palette.tint(light, stops), palette.tint(dark, stops),
                                theme, snapshot.newInstance(policy, theme)));
                        }
                        apply();
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        fail(e);
                    }
                }
            });

            Hooks.install(SettingsActivity.KEY_MATERIAL_COLORS, "materialPicker", () -> {
                Hooks.require("materialPicker", "drawerEntry");
                Copy pickerState = new Copy("pickerState");
                Constructor<?> option = Hooks.constructor("pickerOption");
                Method pickerContent = Hooks.method("pickerContent");
                Method row = Hooks.method("pickerRow");
                Method swatch = Hooks.method("pickerSwatch");
                Method view = Hooks.method("androidView");
                Object unit = Hooks.getStaticObjectField(Hooks.findClass("kotlin.Unit", loader), "INSTANCE");
                ApplicationInfo app = module.getModuleApplicationInfo();
                Object factory = Proxy.newProxyInstance(loader, new Class<?>[]{view.getParameterTypes()[2]}, (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "invoke":
                            Context context = (Context) args[0];
                            ImageView icon = new ImageView(context);
                            try {
                                icon.setImageDrawable(context.getPackageManager().getResourcesForApplication(app)
                                    .getDrawable(R.drawable.ic_palette, null));
                            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
                                Hooks.fail("materialPicker", e);
                            }
                            return icon;
                        case "equals": return proxy == args[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        default: return "Material";
                    }
                });

                // The swatch receives the description but not the id. Give our option a distinct string instance.
                String label = new String("Material");
                ThreadLocal<Object> drawing = new ThreadLocal<>();
                if (!module.deoptimize(swatch)) throw new IllegalStateException("cannot deoptimize " + swatch);
                Hooks.hook(swatch, new Hooks.Callback() {
                    protected void before(Hooks.Param param) throws ReflectiveOperationException {
                        if (param.args[1] != label) return;
                        MaterialColors current = (MaterialColors) get.invoke(available);
                        param.args[4] = packed(current.stops[2][7]);
                        drawing.set(param.args[0]);
                    }

                    protected void after(Hooks.Param param) {
                        drawing.remove();
                    }
                });
                Hooks.hook(Hooks.method("pickerFill"), new Hooks.Callback() {
                    protected void after(Hooks.Param param) throws ReflectiveOperationException {
                        if (drawing.get() == param.args[0]) view.invoke(null, param.args[0], null, factory, null, 0, 6);
                    }
                });

                // Keep the wrapper with the display list so row restarts reuse it and ordinary lists stay untouched.
                class Options extends ArrayList<Object> {
                    Object onSelect;
                }
                Hooks.hook(row, new Hooks.Callback() {
                    protected void before(Hooks.Param param) {
                        if (!(param.args[3] instanceof Options)) return;
                        Options options = (Options) param.args[3];
                        Object click = param.args[4];
                        if (options.onSelect == null) {
                            options.onSelect = Proxy.newProxyInstance(loader, new Class<?>[]{row.getParameterTypes()[4]},
                                (proxy, m, args) -> {
                                    if (m.getName().equals("equals")) return proxy == args[0];
                                    if (m.getName().equals("invoke")) {
                                        boolean material = MATERIAL.equals(args[0]);
                                        select(material);
                                        if (material) return unit;
                                    }
                                    try {
                                        return m.invoke(click, args);
                                    } catch (InvocationTargetException e) {
                                        throw e.getCause();
                                    }
                                });
                        }
                        param.args[4] = options.onSelect;
                    }
                });

                // The preview remembers the theme by id and list, then passes this same State to the row.
                ThreadLocal<Boolean> picking = new ThreadLocal<>();
                Hooks.hook(collect, new Hooks.Callback() {
                    protected void after(Hooks.Param param) {
                        if (picking.get() == null) return;
                        picking.remove();
                        try {
                            Object original = get.invoke(param.getResult());
                            MaterialColors current = (MaterialColors) get.invoke(available);
                            if (current == null || !pickerState.ctor.getDeclaringClass().isInstance(original)) return;
                            Object[] args = pickerState.read(original);
                            Options options = new Options();
                            options.addAll((List<?>) args[0]);
                            options.add(option.newInstance(MATERIAL, label, current.theme));
                            args[0] = options;
                            if (get.invoke(colors) != null) args[1] = MATERIAL;
                            param.setResult(snapshot.newInstance(policy, pickerState.ctor.newInstance(args)));
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            Hooks.fail("materialPicker", e);
                        }
                    }
                });
                Hooks.hook(pickerContent, new Hooks.Callback() {
                    protected void before(Hooks.Param param) {
                        picking.set(true);
                    }

                    protected void after(Hooks.Param param) {
                        picking.remove();
                    }
                });
            });
        });
    }

    private static long packed(int argb) {
        return (long) argb << 32;
    }

    private static int mix(int from, int to, double amount) {
        int rgb = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            rgb |= (int) Math.round(a + amount * (b - a)) << shift;
        }
        return rgb;
    }

    private static void fail(Exception e) {
        try {
            set.invoke(colors, (Object) null);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            e.addSuppressed(ex);
        }
        Hooks.fail("materialColors", e);
    }

    private static final class Copy {
        final Constructor<?> ctor;
        final Field[] fields;
        final Copy[] parts;

        Copy(String key) throws ReflectiveOperationException {
            ctor = Hooks.constructor(key);
            String[] names = Hooks.targets.getProperty(key + "Fields").split(",");
            fields = new Field[names.length];
            parts = new Copy[names.length];
            for (int i = 0; i < names.length; i++) {
                fields[i] = Hooks.findField(ctor.getDeclaringClass(), names[i]);
                Class<?> type = fields[i].getType();
                if (key.equals("chatPalette") && !type.isPrimitive()) parts[i] = new Copy("palette." + type.getName());
            }
        }

        Object[] read(Object original) throws IllegalAccessException {
            Object[] args = new Object[ctor.getParameterCount()];
            for (int i = 0; i < fields.length; i++) args[i] = fields[i].get(original);
            if (args.length > fields.length) args[fields.length] = 0;
            return args;
        }

        Object tint(Object original, int[][] stops) throws ReflectiveOperationException {
            Object[] args = read(original);
            // AuraColors constructor order: isLight, background, highlight, elevated, ..., secondaryText.
            Tint tint = new Tint(stops, (boolean) args[0], (long) args[1], (long) args[3], (long) args[8]);
            if (!tint.light) {
                // errorText, destructiveText, error, negativeAccent and the shared destructive button fill.
                for (int i : new int[]{13, 14, 46, 51, 22}) args[i] = Tint.red((long) args[i], tint.surface, i == 22);
            }
            apply(args, tint);
            // Link and primaryButtonBackground share a source color but need different tones.
            double bubble = Tint.luminance(tint.raised[tint.light ? 3 : 10]);
            int tone = 7;
            if (tint.light) {
                double max = (Math.min(tint.surface, bubble) + 0.05) / 4.5 - 0.05;
                while (tone < tint.accent.length - 1 && Tint.luminance(tint.accent[tone]) > max) tone++;
            } else {
                double min = 4.5 * (Math.max(tint.surface, bubble) + 0.05) - 0.05;
                while (tone > 0 && Tint.luminance(tint.accent[tone]) < min) tone--;
            }
            args[11] = packed(tint.accent[tone]);
            return ctor.newInstance(args);
        }

        void apply(Object[] args, Tint tint) throws ReflectiveOperationException {
            for (int i = 0; i < fields.length; i++) {
                if (parts[i] != null) {
                    Object[] part = parts[i].read(args[i]);
                    if (!tint.light && i == 17) part[0] = Tint.red((long) part[0], tint.button, false);
                    parts[i].apply(part, tint);
                    args[i] = parts[i].ctor.newInstance(part);
                } else if (args[i] instanceof Long) args[i] = tint.map((long) args[i]);
            }
        }
    }

    private static final class Tint {
        final int[] neutral, raised, accent;
        final boolean light;
        final long background, secondary;
        final int base;
        final double from, to, scale, surface, button;

        Tint(int[][] stops, boolean light, long background, long elevated, long secondary) {
            neutral = stops[0];
            raised = stops[1];
            accent = stops[2];
            this.light = light;
            this.background = background;
            this.secondary = secondary;
            base = neutral[light ? 1 : 11];
            from = lightness((int) (background >>> 32));
            to = lightness(base);
            // The lifted background leaves less room, so surfaces move closer together and the highest stays near Muse's own.
            double top = lightness((int) (elevated >>> 32));
            scale = light ? 1 : Math.min(1, (24 - to) / (top - from));
            surface = luminance((int) (map(elevated) >>> 32));
            button = Math.max(surface, luminance(stops[3][1]));
        }

        private static long red(long packed, double background, boolean fill) {
            int original = (int) (packed >>> 32), rgb = original;
            double minimum = 4.5 * (background + 0.05) - 0.05;
            for (int i = 1; i <= 255 && luminance(rgb) < minimum; i++) {
                int next = mix(original, 0xffffffff, i / 255.0);
                // MuseUI also uses the destructive fill for negative text. Keep white on it at 3.5:1.
                if (fill && luminance(next) > 0.25) break;
                rgb = next;
            }
            return packed(rgb);
        }

        long map(long packed) {
            if ((int) packed != 0 || packed >>> 56 == 0) return packed;
            if (packed == background) return (long) base << 32;
            int rgb = (int) (packed >>> 32);
            int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
            int spread = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            double l = lightness(rgb);
            int[] ramp = neutral;
            if (spread > 30) {
                // Muse uses blue for its accent, links, primary actions and input selection.
                if (b <= g || g <= r) return packed;
                ramp = accent;
            } else if (!light && packed == secondary) {
                l = 100;
            } else if (!light && l > 90 && rgb >>> 24 <= 0x40) {
                // Translucent fills; pure white would leave them gray.
                ramp = raised;
                l = 80;
            } else if (rgb >>> 24 == 255 && (light ? l > 85 : l > 8 && l < 35)) {
                ramp = raised;
                if (!light) l = to + (l - from) * scale;
            }
            return (long) ((rgb & 0xff000000) | (interpolate(ramp, l) & 0xffffff)) << 32;
        }

        private static int interpolate(int[] stops, double l) {
            double high = lightness(stops[0]);
            for (int i = 1; i < stops.length; i++) {
                double low = lightness(stops[i]);
                if (l >= low) {
                    return mix(stops[i - 1], stops[i], (high - l) / (high - low));
                }
                high = low;
            }
            return stops[stops.length - 1];
        }

        private static double lightness(int rgb) {
            double y = luminance(rgb);
            return y <= 216.0 / 24389 ? y * 24389 / 27 : 116 * Math.cbrt(y) - 16;
        }

        private static double luminance(int rgb) {
            return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8) + 0.0722 * linear(rgb);
        }

        private static double linear(int channel) {
            double c = (channel & 255) / 255.0;
            return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }
}
