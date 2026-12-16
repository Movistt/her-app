package com.her.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks the published version.json, downloads the new APK and hands it to the system installer. */
final class Updater {
    static boolean pending;

    /** after the user allowed installs from this app, start the already downloaded update */
    static void resume(Activity a) {
        if (!pending || !a.getPackageManager().canRequestPackageInstalls() || !new File(a.getCacheDir(), "update.apk").exists()) return;
        pending = false; install(a);
    }

    private static void install(Activity a) {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://com.her.nativeapp.apk/update.apk"), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }

    static final String BASE = "https://movistt.github.io/her-app/native/";
    interface Result { void done(String status, String detail); }

    static String versionName(Activity a) {
        try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }
    static int versionCode(Activity a) {
        try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    /** status: same | installing | needperm | error. Runs on a worker thread, callback on the UI thread. */
    static void check(Activity a, Result r) {
        new Thread(() -> {
            String st, dt = "";
            try {
                JSONObject v = new JSONObject(new String(get(BASE + "version.json?t=" + System.currentTimeMillis()), "UTF-8"));
                if (v.getInt("code") <= versionCode(a)) { st = "same"; }
                else {
                    byte[] apk = get(v.optString("url", BASE + "HER-native.apk") + "?t=" + System.currentTimeMillis());
                    try (FileOutputStream o = new FileOutputStream(new File(a.getCacheDir(), "update.apk"))) { o.write(apk); }
                    dt = v.optString("name", "");
                    if (!a.getPackageManager().canRequestPackageInstalls()) {
                        st = "needperm"; pending = true;
                        a.runOnUiThread(() -> a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()))));
                    } else {
                        st = "installing";
                        a.runOnUiThread(() -> install(a));
                    }
                }
            } catch (Exception e) { st = "error"; dt = String.valueOf(e.getMessage()); }
            String fs = st, fd = dt;
            a.runOnUiThread(() -> r.done(fs, fd));
        }).start();
    }

    private static byte[] get(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(30000); c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        try (InputStream in = c.getInputStream()) { return Store.readAll(in); }
    }
}
