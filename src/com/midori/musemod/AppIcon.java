package com.midori.musemod;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.os.UserHandle;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.api.XposedModule;

// Launchers draw the icon, so the avatar goes from Muse to the settings and from there to the launcher.
final class AppIcon {
    static final String AVATAR = "avatar";
    // Adaptive icons are 108 dp wide and show the middle 72 dp.
    private static final int SIZE = 432, VISIBLE = 288;

    private static final Map<LauncherApps.Callback, Handler> callbacks = new HashMap<>();
    private static XposedModule module;
    private static SharedPreferences prefs;
    private static SharedPreferences.OnSharedPreferenceChangeListener listener;
    private static LauncherApps apps;
    private static Bitmap avatar;
    private static int loaded;

    // Every avatar gets its own file, so the launcher never reads one that is being written.
    static String file(int hash) {
        return AVATAR + "-" + Integer.toHexString(hash);
    }

    // Null without a custom avatar.
    static byte[] read(Context muse) throws IOException {
        boolean dark = (muse.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        // Muse only downloads the variant for the theme in use.
        File latest = latest(muse, dark ? "dark-avatar-" : "avatar-");
        if (latest == null) latest = latest(muse, dark ? "avatar-" : "dark-avatar-");
        if (latest == null) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(latest.getPath(), options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Math.min(options.outWidth, options.outHeight) / VISIBLE);
        Bitmap source = BitmapFactory.decodeFile(latest.getPath(), options);
        if (source == null) throw new IOException("unreadable avatar");

        Bitmap icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(icon);
        int corner = source.getPixel(0, 0);
        canvas.drawColor(Color.alpha(corner) == 255 ? corner : Color.WHITE);
        int side = Math.min(source.getWidth(), source.getHeight()), edge = (SIZE - VISIBLE) / 2;
        int left = (source.getWidth() - side) / 2, top = (source.getHeight() - side) / 2;
        canvas.drawBitmap(source, new Rect(left, top, left + side, top + side),
            new Rect(edge, edge, edge + VISIBLE, edge + VISIBLE), new Paint(Paint.FILTER_BITMAP_FLAG));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        icon.compress(Bitmap.CompressFormat.WEBP, 95, out);
        return out.toByteArray();
    }

    // For launchers that take a plain picture and shape it themselves.
    static byte[] square(byte[] image) {
        int edge = (SIZE - VISIBLE) / 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bitmap.createBitmap(BitmapFactory.decodeByteArray(image, 0, image.length), edge, edge, VISIBLE, VISIBLE)
            .compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    private static File latest(Context muse, String prefix) {
        File[] files = new File(muse.getFilesDir(), "avatar_cache").listFiles((dir, name) -> name.startsWith(prefix));
        File latest = null;
        if (files != null) {
            for (File f : files) {
                if (latest == null || f.lastModified() > latest.lastModified()) latest = f;
            }
        }
        return latest;
    }

    static void install(XposedModule xposed) {
        try {
            module = xposed;
            prefs = xposed.getRemotePreferences(SettingsActivity.PREFS);
            Hooks.hook(Resources.class.getMethod("getDrawableForDensity", int.class, int.class, Resources.Theme.class), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    // Muse's only adaptive icon is the app icon.
                    if (!(param.getResult() instanceof AdaptiveIconDrawable)) return;
                    Resources resources = (Resources) param.thisObject;
                    if (!MainHook.TARGET_PKG.equals(resources.getResourcePackageName((int) param.args[0]))) return;
                    Drawable icon = icon(resources);
                    if (icon != null) param.setResult(icon);
                }
            });
            // Some launchers get here without passing the hook above.
            Hooks.hook(LauncherActivityInfo.class.getMethod("getIcon", int.class), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    LauncherActivityInfo info = (LauncherActivityInfo) param.thisObject;
                    if (!MainHook.TARGET_PKG.equals(info.getComponentName().getPackageName())) return;
                    Drawable icon = icon(Resources.getSystem());
                    if (icon != null) param.setResult(icon);
                }
            });
            // Launchers cache icons until the app changes, so tell them it did.
            Hooks.hook(LauncherApps.class.getMethod("registerCallback", LauncherApps.Callback.class, Handler.class), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    LauncherApps.Callback callback = (LauncherApps.Callback) param.args[0];
                    if (callback == null) return;
                    Handler handler = param.args[1] != null ? (Handler) param.args[1] : new Handler();
                    synchronized (callbacks) {
                        apps = (LauncherApps) param.thisObject;
                        callbacks.put(callback, handler);
                    }
                    if (prefs.contains(SettingsActivity.KEY_APP_ICON_HASH)) handler.postDelayed(() -> changed(callback), 3000);
                }
            });
            Hooks.hook(LauncherApps.class.getMethod("unregisterCallback", LauncherApps.Callback.class), new Hooks.Callback() {
                @Override
                protected void before(Hooks.Param param) {
                    synchronized (callbacks) {
                        callbacks.remove(param.args[0]);
                    }
                }
            });
            listener = (changed, key) -> {
                if (!SettingsActivity.KEY_APP_ICON.equals(key) && !SettingsActivity.KEY_APP_ICON_HASH.equals(key)) return;
                synchronized (callbacks) {
                    callbacks.forEach((callback, handler) -> handler.post(() -> changed(callback)));
                }
            };
            prefs.registerOnSharedPreferenceChangeListener(listener);
        } catch (Throwable t) {
            Hooks.log("app icon unavailable: " + t);
        }
    }

    private static void changed(LauncherApps.Callback callback) {
        synchronized (callbacks) {
            if (!callbacks.containsKey(callback)) return;
        }
        try {
            for (UserHandle user : apps.getProfiles()) callback.onPackageChanged(MainHook.TARGET_PKG, user);
        } catch (RuntimeException e) {
            Hooks.log("app icon refresh failed: " + e);
        }
    }

    private static synchronized Drawable icon(Resources resources) {
        int hash = prefs.getInt(SettingsActivity.KEY_APP_ICON_HASH, 0);
        if (hash == 0 || !prefs.getBoolean(SettingsActivity.KEY_APP_ICON, false)) return null;
        if (hash != loaded) {
            Bitmap bitmap;
            try (ParcelFileDescriptor file = module.openRemoteFile(file(hash))) {
                bitmap = BitmapFactory.decodeFileDescriptor(file.getFileDescriptor());
            } catch (IOException | RuntimeException e) {
                return null;
            }
            if (bitmap == null) return null;
            avatar = bitmap;
            loaded = hash;
        }
        return new AdaptiveIconDrawable(new ColorDrawable(avatar.getPixel(0, 0)), new BitmapDrawable(resources, avatar));
    }
}
