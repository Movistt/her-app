package com.her.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.InputStream;

public class MainActivity extends Activity {
    private java.util.function.Consumer<Uri> pendingPick;
    private Store store; private Pages pages; private Pager pager; private TabBar tabs; private FrameLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        build(0);
        if (Welcome.needed(this)) Welcome.show(this);
    }

    private void build(int start) {
        Theme.init(this);
        Window w = getWindow();
        w.setStatusBarColor(Theme.bg); w.setNavigationBarColor(Theme.bg);
        w.getDecorView().setBackgroundColor(Theme.bg);
        w.getDecorView().setSystemUiVisibility(Theme.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        float d = getResources().getDisplayMetrics().density;
        pages = new Pages(this, store);
        pages.onImport = this::pickBackup; pages.onExport = this::saveBackup;
        pages.picker = cb -> Gallery.show(this, false, cb, null);
        pages.onChanged = () -> build(pager.index());
        root = new FrameLayout(this); root.setBackgroundColor(Theme.bg);
        pager = new Pager(this);
        pager.addView(pages.home()); pager.addView(pages.pictures()); pager.addView(pages.letters()); pager.addView(pages.about()); pager.addView(pages.wishlist());
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        tabs = new TabBar(this); tabs.pager = pager;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, Math.round(64 * d), Gravity.BOTTOM);
        lp.setMargins(Math.round(12 * d), 0, Math.round(12 * d), Math.round(12 * d));
        root.addView(tabs, lp);
        tabs.setElevation(10 * d);
        pager.listener = new Pager.Listener() {
            @Override public void onPos(float p) { tabs.setPos(p); }
            @Override public void onSettled(int i) {
                if (i != 4) pages.lock();
                if (i != lastTab) { lastTab = i; tabs.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }
            }
            @Override public void onTarget(int i) { if (i != 0) pages.animateIn(pager.getChildAt(i)); }
        };
        lastTab = start; setContentView(root);
        if (SettingsPanel.reopen) { SettingsPanel.reopen = false; root.post(() -> pages.openSettings()); }
        pager.post(() -> {
            pager.jump(start); tabs.setPos(start);
            if (intro && start == 0 && pages.homeView != null) {
                intro = false;
                tabs.setAlpha(0f); tabs.setTranslationY(70 * d);
                pages.homeView.startIntro(() -> tabs.animate().alpha(1f).translationY(0).setDuration(700).setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start());
            }
        });
    }
    private boolean intro = true; private int lastTab = -1;

    @Override protected void onResume() {
        super.onResume(); Updater.resume(this);
        if (store.dataFile.lastModified() != store.stamp) { // something was added from a widget
            Sheet.dismissCurrent(); SettingsPanel.current = null; store = new Store(this); build(pager.index());
        }
    }
    @Override protected void onPause() { super.onPause(); Widgets.updateAll(this); }

    @Override protected void onStop() { super.onStop(); if (pages != null) pages.lock(); }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) { if (req == Gallery.REQ) Gallery.permissionResult(); }

    @Override public void onBackPressed() { if (Welcome.back() || SettingsPanel.back()) return; if (Sheet.dismissCurrent() || PinEditor.dismiss() || AvatarEditor.dismiss() || Gallery.dismiss()) return; if (pager != null && pager.index() == 3 && pages.aboutBack()) return; super.onBackPressed(); }

    private void saveBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json"); i.putExtra(Intent.EXTRA_TITLE, "HER-backup.json");
        startActivityForResult(i, 9);
    }

    private void pickBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        startActivityForResult(i, 7);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 8 && res == RESULT_OK && data != null && pendingPick != null) { pendingPick.accept(data.getData()); pendingPick = null; return; }
        if (req == 9 && res == RESULT_OK && data != null) {
            Uri o = data.getData(); Sheet.toast(this, "Saving backup …");
            new Thread(() -> { try (java.io.OutputStream os = getContentResolver().openOutputStream(o)) { store.exportBackup(os); runOnUiThread(() -> Sheet.toast(this, "Backup saved")); } catch (Exception e) { runOnUiThread(() -> Sheet.toast(this, "Backup failed: " + e.getMessage())); } }).start();
            return;
        }
        if (req != 7 || res != RESULT_OK || data == null) return;
        Uri u = data.getData();
        Sheet.toast(this, "Importing …");
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(u)) {
                String s = store.importBackup(in);
                runOnUiThread(() -> { Sheet.toast(this, "Imported: " + s); build(0); });
            } catch (Exception e) { runOnUiThread(() -> Sheet.toast(this, "Import failed: " + e.getMessage())); }
        }).start();
    }
}
