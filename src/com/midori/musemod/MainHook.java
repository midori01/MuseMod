package com.midori.musemod;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioAttributes;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import io.github.libxposed.api.XposedModule;

public class MainHook extends XposedModule {
    static final String TAG = "MuseMod";
    static final String TARGET_PKG = "com.facebook.aura";
    private static final String TARGET_CLASS = "com.facebook.aura.widgets.homescreen.AgentWidgetStore";
    private static final String COMPONENTS_CLASS = "com.facebook.aura.widgets.homescreen.WidgetComponentsKt";
    private static final String ASK_BAR_AGENT_CLASS = "com.facebook.aura.widgets.homescreen.AskBarWidgetKt$AskBarAgent$1";
    private static final String BUTTON_COLOR_FIELD = "widgetButtonColor";
    private static final int CORE_BG_DIST = 12;
    private static final int FEATHER_MAX_DIST = 72;
    private static MainHook instance;
    private static SharedPreferences prefs;

    static boolean pref(String key, boolean def) {
        try {
            if (prefs == null) prefs = instance.getRemotePreferences(SettingsActivity.PREFS);
            return prefs.getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!TARGET_PKG.equals(param.getPackageName())) return;
        instance = this;
        Hooks.init(this);
        ClassLoader classLoader = param.getClassLoader();

        try {
            Hooks.findAndHookMethod(
                TARGET_CLASS,
                classLoader,
                "loadAvatar",
                Context.class,
                String.class,
                new Hooks.Callback() {
                    @Override
                    protected void after(Hooks.Param param) {
                        Object result = param.getResult();
                        if (!(result instanceof Bitmap) || !pref(SettingsActivity.KEY_TRANSPARENT_WIDGETS, true)) {
                            return;
                        }
                        Bitmap original = (Bitmap) result;
                        try {
                            Bitmap processed = removeSolidBackground(original);
                            if (processed != null && processed != original) {
                                param.setResult(processed);
                            }
                        } catch (Throwable t) {
                            Hooks.log(TAG + ": bitmap processing failed: " + t);
                        }
                    }
                }
            );
            Hooks.log(TAG + ": hooked " + TARGET_CLASS + ".loadAvatar");
        } catch (Throwable t) {
            Hooks.log(TAG + ": failed to hook loadAvatar: " + t);
        }

        hookAskBarAvatarCircle(classLoader);
        UsageIndicator.install(classLoader);
        AvatarChromaKey.install(classLoader);
        hookCallAudio();
    }

    // Screen recording captures only media, game and unknown usages, so play
    // call audio as media when the option is on.
    private static void hookCallAudio() {
        try {
            Hooks.findAndHookMethod(AudioAttributes.Builder.class, "build", new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    AudioAttributes attrs = (AudioAttributes) param.getResult();
                    if (attrs.getUsage() == AudioAttributes.USAGE_VOICE_COMMUNICATION && pref(SettingsActivity.KEY_RECORDABLE_CALLS, false)) {
                        param.setResult(new AudioAttributes.Builder(attrs).setUsage(AudioAttributes.USAGE_MEDIA).build());
                    }
                }
            });
            Hooks.log(TAG + ": hooked call audio attributes");
        } catch (Throwable t) {
            Hooks.log(TAG + ": failed to hook call audio: " + t);
        }
    }

    // The ask bar draws the avatar on a circle filled with the button color; swap it for a transparent one while that row composes.
    private static void hookAskBarAvatarCircle(ClassLoader classLoader) {
        try {
            Class<?> agentClass = Hooks.findClass(ASK_BAR_AGENT_CLASS, classLoader);
            Hooks.hookAllMethods(agentClass, "invoke", new Hooks.Callback() {
                private final ThreadLocal<int[]> depth = new ThreadLocal<int[]>() {
                    @Override
                    protected int[] initialValue() {
                        return new int[1];
                    }
                };
                private Field buttonField;
                private Object buttonColor;
                private Object transparentColor;
                private boolean failed;

                @Override
                protected void before(Hooks.Param param) {
                    int[] d = depth.get();
                    if (d[0]++ == 0 && pref(SettingsActivity.KEY_TRANSPARENT_WIDGETS, true) && prepare(classLoader)) {
                        setButtonColor(transparentColor);
                    }
                }

                @Override
                protected void after(Hooks.Param param) {
                    int[] d = depth.get();
                    if (--d[0] == 0 && transparentColor != null) {
                        setButtonColor(buttonColor);
                    }
                }

                private synchronized boolean prepare(ClassLoader cl) {
                    if (transparentColor != null) return true;
                    if (failed) return false;
                    try {
                        Class<?> components = Hooks.findClass(COMPONENTS_CLASS, cl);
                        Field field = Hooks.findField(components, BUTTON_COLOR_FIELD);
                        Object original = field.get(null);
                        Constructor<?> ctor = original.getClass().getDeclaredConstructor(long.class, long.class);
                        ctor.setAccessible(true);
                        buttonField = field;
                        buttonColor = original;
                        transparentColor = ctor.newInstance(0L, 0L);
                        return true;
                    } catch (Throwable t) {
                        failed = true;
                        Hooks.log(TAG + ": ask bar avatar circle unavailable: " + t);
                        return false;
                    }
                }

                private void setButtonColor(Object color) {
                    try {
                        buttonField.set(null, color);
                    } catch (Throwable t) {
                        Hooks.log(TAG + ": failed to swap button color: " + t);
                    }
                }
            });
            Hooks.log(TAG + ": hooked " + ASK_BAR_AGENT_CLASS);
        } catch (Throwable t) {
            Hooks.log(TAG + ": failed to hook ask bar avatar: " + t);
        }
    }

    private static Bitmap removeSolidBackground(Bitmap src) {
        if (src == null || src.isRecycled()) {
            return src;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        if (w < 4 || h < 4) {
            return src;
        }

        Bitmap work = src;
        if (src.getConfig() == Bitmap.Config.HARDWARE) {
            work = src.copy(Bitmap.Config.ARGB_8888, false);
            if (work == null) {
                return src;
            }
        }

        try {
            int c0 = work.getPixel(0, 0);
            int c1 = work.getPixel(w - 1, 0);
            int c2 = work.getPixel(0, h - 1);
            int c3 = work.getPixel(w - 1, h - 1);

            Boolean isDarkBg = detectSolidBackground(c0, c1, c2, c3);
            if (isDarkBg == null) {
                return src;
            }
            final boolean darkBg = isDarkBg;

            int total = w * h;
            int[] pixels = new int[total];
            work.getPixels(pixels, 0, w, 0, 0, w, h);

            boolean[] visited = new boolean[total];
            boolean[] cleared = new boolean[total];
            int[] queue = new int[total];
            int head = 0;
            int tail = 0;

            for (int x = 0; x < w; x++) {
                int top = x;
                if (!visited[top] && bgDist(pixels[top], darkBg) <= CORE_BG_DIST) {
                    visited[top] = true;
                    queue[tail++] = top;
                }
                int bottom = (h - 1) * w + x;
                if (!visited[bottom] && bgDist(pixels[bottom], darkBg) <= CORE_BG_DIST) {
                    visited[bottom] = true;
                    queue[tail++] = bottom;
                }
            }
            for (int y = 1; y < h - 1; y++) {
                int left = y * w;
                if (!visited[left] && bgDist(pixels[left], darkBg) <= CORE_BG_DIST) {
                    visited[left] = true;
                    queue[tail++] = left;
                }
                int right = y * w + (w - 1);
                if (!visited[right] && bgDist(pixels[right], darkBg) <= CORE_BG_DIST) {
                    visited[right] = true;
                    queue[tail++] = right;
                }
            }

            while (head < tail) {
                int idx = queue[head++];
                pixels[idx] = 0x00000000;
                cleared[idx] = true;

                int x = idx % w;
                int y = idx / w;

                if (x > 0) {
                    int n = idx - 1;
                    if (!visited[n] && bgDist(pixels[n], darkBg) <= CORE_BG_DIST) {
                        visited[n] = true;
                        queue[tail++] = n;
                    }
                }
                if (x + 1 < w) {
                    int n = idx + 1;
                    if (!visited[n] && bgDist(pixels[n], darkBg) <= CORE_BG_DIST) {
                        visited[n] = true;
                        queue[tail++] = n;
                    }
                }
                if (y > 0) {
                    int n = idx - w;
                    if (!visited[n] && bgDist(pixels[n], darkBg) <= CORE_BG_DIST) {
                        visited[n] = true;
                        queue[tail++] = n;
                    }
                }
                if (y + 1 < h) {
                    int n = idx + w;
                    if (!visited[n] && bgDist(pixels[n], darkBg) <= CORE_BG_DIST) {
                        visited[n] = true;
                        queue[tail++] = n;
                    }
                }
            }

            // Anti-aliased edge feathering + color decontamination for 1px boundary
            for (int i = 0; i < tail; i++) {
                int idx = queue[i];
                int x = idx % w;
                int y = idx / w;

                if (x > 0) featherPixel(pixels, cleared, idx - 1, darkBg);
                if (x + 1 < w) featherPixel(pixels, cleared, idx + 1, darkBg);
                if (y > 0) featherPixel(pixels, cleared, idx - w, darkBg);
                if (y + 1 < h) featherPixel(pixels, cleared, idx + w, darkBg);
            }

            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setHasAlpha(true);
            out.setPixels(pixels, 0, w, 0, 0, w, h);
            return out;
        } finally {
            if (work != src) {
                work.recycle();
            }
        }
    }

    private static Boolean detectSolidBackground(int c0, int c1, int c2, int c3) {
        if (isBlack(c0) && isBlack(c1) && isBlack(c2) && isBlack(c3)) {
            return Boolean.TRUE;
        }
        if (isWhite(c0) && isWhite(c1) && isWhite(c2) && isWhite(c3)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static boolean isBlack(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a < 240) return false;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return r <= 18 && g <= 18 && b <= 18;
    }

    private static boolean isWhite(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a < 240) return false;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return r >= 237 && g >= 237 && b >= 237;
    }

    private static int bgDist(int argb, boolean darkBg) {
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) return 0;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        if (darkBg) {
            int m = r > g ? r : g;
            return m > b ? m : b;
        } else {
            int m = r < g ? r : g;
            m = m < b ? m : b;
            return 255 - m;
        }
    }

    private static void featherPixel(int[] pixels, boolean[] cleared, int idx, boolean darkBg) {
        if (cleared[idx]) {
            return;
        }
        int argb = pixels[idx];
        int origA = (argb >>> 24) & 0xFF;
        if (origA == 0) {
            cleared[idx] = true;
            return;
        }
        int dist = bgDist(argb, darkBg);
        if (dist >= FEATHER_MAX_DIST) {
            return;
        }
        cleared[idx] = true;
        if (dist <= CORE_BG_DIST) {
            pixels[idx] = 0x00000000;
            return;
        }

        float alphaF = (float) (dist - CORE_BG_DIST) / (float) (FEATHER_MAX_DIST - CORE_BG_DIST);
        int newA = Math.max(1, Math.min(255, Math.round(alphaF * origA)));
        float aNorm = newA / 255.0f;

        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        if (darkBg) {
            r = clampByte(Math.round(r / aNorm));
            g = clampByte(Math.round(g / aNorm));
            b = clampByte(Math.round(b / aNorm));
        } else {
            float bgMix = 255.0f * (1.0f - aNorm);
            r = clampByte(Math.round((r - bgMix) / aNorm));
            g = clampByte(Math.round((g - bgMix) / aNorm));
            b = clampByte(Math.round((b - bgMix) / aNorm));
        }

        pixels[idx] = (newA << 24) | (r << 16) | (g << 8) | b;
    }

    private static int clampByte(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
