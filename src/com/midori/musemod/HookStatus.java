package com.midori.musemod;

import android.app.Application;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// The settings ask for the state, because Muse may not be allowed to see MuseMod.
final class HookStatus {
    static final String ACTION = "com.midori.musemod.HOOK_STATUS";
    static final String PERMISSION = "com.midori.musemod.permission.HOOK_STATUS";

    static void install(ApplicationInfo module) {
        try {
            long moduleVersion = ApplicationInfo.class.getField("longVersionCode").getLong(module);
            Hooks.hook(Instrumentation.class.getMethod("callApplicationOnCreate", Application.class), new Hooks.Callback() {
                @Override
                protected void after(Hooks.Param param) {
                    if (Application.getProcessName().equals(MainHook.TARGET_PKG)) listen((Application) param.args[0], moduleVersion);
                }
            });
        } catch (Throwable t) {
            Hooks.log("hook status unavailable: " + t);
        }
    }

    private static void listen(Context context, long module) {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context receiverContext, Intent intent) {
                if (intent.getBooleanExtra(AppIcon.AVATAR, false)) {
                    PendingResult pending = goAsync();
                    new Thread(() -> {
                        try {
                            pending.getResultExtras(true).putByteArray(AppIcon.AVATAR, AppIcon.read(context));
                        } catch (Throwable t) {
                            Hooks.log("avatar unavailable: " + t);
                        }
                        pending.finish();
                    }).start();
                    return;
                }
                try {
                    JSONObject reply = new JSONObject().put("module", module)
                        .put("muse", muse(context).getLongVersionCode()).put("hooks", Hooks.report())
                        .put("tabs", Navigation.tabs == null ? null : new JSONArray(Navigation.tabs));
                    SharedPreferences material = context.getSharedPreferences("musemod-material", Context.MODE_PRIVATE);
                    if (material.contains(SettingsActivity.KEY_MATERIAL_SET)) {
                        reply.put("material", new JSONObject()
                            .put("on", material.getBoolean(SettingsActivity.KEY_MATERIAL_COLORS, false))
                            .put("time", material.getLong(SettingsActivity.KEY_MATERIAL_SET, 0)));
                    }
                    setResultData(reply.toString());
                } catch (JSONException | PackageManager.NameNotFoundException e) {
                    Hooks.log("hook status unavailable: " + e);
                }
            }
        };
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? Context.RECEIVER_EXPORTED : 0;
        context.registerReceiver(receiver, new IntentFilter(ACTION), PERMISSION, null, flags);
    }

    static PackageInfo muse(Context context) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(MainHook.TARGET_PKG, 0);
    }
}
