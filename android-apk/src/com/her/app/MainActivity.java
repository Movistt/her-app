package com.her.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String HOST = "appassets.local";
    private WebView web;
    private ValueCallback<Uri[]> chooser;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int bg = night ? Color.parseColor("#0d0b0a") : Color.parseColor("#fbf6ef");
        Window w = getWindow();
        w.setStatusBarColor(bg); w.setNavigationBarColor(bg);
        if (!night) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        web = new WebView(this);
        web.setBackgroundColor(bg);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String path = u.getPath();
                if (path == null || path.equals("/")) path = "/HER.html";
                try {
                    File cached = new File(getFilesDir(), "HER.html");
                    InputStream in = path.equals("/HER.html") && cached.exists() ? new FileInputStream(cached) : getAssets().open(path.substring(1));
                    return new WebResourceResponse(mime(path), "UTF-8", in);
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not found", null, null);
                }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) {}
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                try { startActivityForResult(p.createIntent(), 1); }
                catch (Exception e) { chooser = null; return false; }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "HerApp");
        dropStaleCache();
        checkForUpdate();
        if (b != null) web.restoreState(b); else web.loadUrl("https://" + HOST + "/HER.html");
    }


    // ---- updates: HER.html is fetched from the web in the background and used from the next start on ----
    private static final String UPDATE_URL = "https://movistt.github.io/her-app/HER.html";

    /** A freshly installed APK carries a newer bundled page than any older downloaded copy. */
    private void dropStaleCache() {
        try {
            File c = new File(getFilesDir(), "HER.html");
            long installed = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
            if (c.exists() && c.lastModified() < installed) c.delete();
        } catch (Exception ignored) {}
    }

    /** Returns "new" (downloaded), "same" (already the latest) or "error". */
    private String fetchUpdate() {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_URL + "?t=" + System.currentTimeMillis()).openConnection();
            c.setConnectTimeout(8000); c.setReadTimeout(15000);
            c.setUseCaches(false);
            if (c.getResponseCode() != 200) return "error";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            byte[] data = out.toByteArray();
            String text = new String(data, "UTF-8");
            if (data.length < 50000 || !text.contains("</html>")) return "error"; // incomplete: keep what we have
            File dst = new File(getFilesDir(), "HER.html");
            byte[] have = dst.exists() ? java.nio.file.Files.readAllBytes(dst.toPath()) : readAsset();
            if (java.util.Arrays.equals(have, data)) return "same";
            File tmp = new File(getFilesDir(), "HER.html.tmp");
            try (FileOutputStream fo = new FileOutputStream(tmp)) { fo.write(data); }
            return tmp.renameTo(dst) ? "new" : "error";
        } catch (Exception e) { return "error"; }
    }

    private byte[] readAsset() throws IOException {
        try (InputStream in = getAssets().open("HER.html"); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }

    private void checkForUpdate() {
        new Thread(() -> {
            if (fetchUpdate().equals("new")) runOnUiThread(() -> android.widget.Toast.makeText(this, "Update geladen – beim nächsten Start aktiv", android.widget.Toast.LENGTH_LONG).show());
        }).start();
    }

    /** Called from the settings page ("Check for updates"). */
    private class Bridge {
        @JavascriptInterface public void update() {
            new Thread(() -> {
                String r = fetchUpdate();
                runOnUiThread(() -> web.evaluateJavascript("window.__herUpdate && window.__herUpdate('" + r + "')", null));
            }).start();
        }
        @JavascriptInterface public void reload() { runOnUiThread(() -> web.reload()); }
    }
    private static String mime(String p) {
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && chooser != null) {
            chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            chooser = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
