package com.midori.musemod;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

import org.json.JSONObject;

final class Updates {
    private static final String CHANNEL = "musemod_updates";
    private static final String LATEST = "https://api.github.com/repos/midori01/MuseMod/releases/latest";
    private static final long INTERVAL = 12 * 60 * 60 * 1000L;
    private static final long RETRY = 15 * 60 * 1000L;
    private static volatile long nextCheck;
    private static volatile String available;

    static JSONObject latest() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(LATEST).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            return new JSONObject(in.lines().collect(Collectors.joining()));
        } finally {
            conn.disconnect();
        }
    }

    static boolean newer(String latest, String current) {
        String[] a = latest.split("\\."), b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    static void onResume(Context context, String apk) {
        if (!MainHook.pref(SettingsActivity.KEY_UPDATE_IN_MUSE, true) || System.currentTimeMillis() < nextCheck) return;
        new Thread(() -> {
            try {
                check(context, context.getPackageManager().getPackageArchiveInfo(apk, 0), apk);
            } catch (Exception ignored) {
            }
            context.getMainExecutor().execute(DrawerEntry::refresh);
        }).start();
    }

    // The newer version found by the last check, or null.
    static String available() {
        return MainHook.pref(SettingsActivity.KEY_UPDATE_IN_MUSE, true) ? available : null;
    }

    private static void check(Context context, PackageInfo module, String apk) throws Exception {
        try (RandomAccessFile state = new RandomAccessFile(new File(context.getFilesDir(), "musemod-update"), "rw");
             FileLock lock = state.getChannel().tryLock()) {
            if (lock == null) return;
            long now = System.currentTimeMillis();
            long last = 0;
            String lastTag = "";
            try {
                last = state.readLong();
                if (state.length() > 8) {
                    lastTag = state.readUTF();
                    found(lastTag, module);
                }
            } catch (IOException | NumberFormatException unreadable) {
                last = 0;
            }
            nextCheck = last + INTERVAL;
            if (now < nextCheck) return;
            nextCheck = now + RETRY;
            JSONObject release = latest();
            String tag = release.getString("tag_name");
            boolean update = found(tag, module);
            state.seek(0);
            state.writeLong(now);
            state.writeUTF(tag);
            state.setLength(state.getFilePointer());
            nextCheck = now + INTERVAL;
            if (update && !tag.equals(lastTag) && MainHook.pref(SettingsActivity.KEY_UPDATE_IN_MUSE, true)) announce(context, module, apk, release);
        }
    }

    private static boolean found(String tag, PackageInfo module) {
        String version = tag.replaceFirst("^v", "");
        boolean update = newer(version, module.versionName);
        available = update ? version : null;
        return update;
    }

    private static void announce(Context context, PackageInfo module, String apk, JSONObject release) throws Exception {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return;
        module.applicationInfo.sourceDir = module.applicationInfo.publicSourceDir = apk;
        Resources res = context.getPackageManager().getResourcesForApplication(module.applicationInfo);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, res.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(release.getString("html_url")));
        PendingIntent tap = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE);
        manager.notify(CHANNEL, 1, new Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(res.getString(R.string.update_notify_title, available))
            .setContentText(res.getString(R.string.update_notify_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build());
    }
}
