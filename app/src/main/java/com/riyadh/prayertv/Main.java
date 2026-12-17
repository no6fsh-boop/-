package com.riyadh.prayertv;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

public class Main extends Activity {
    private static final int FULL = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
    static volatile boolean visible;
    private static Main current;
    private WebView web;

    /** تستدعيها صفحة index.html باسم Native. */
    public class Bridge {
        @JavascriptInterface public void save(String schedule, int muezzin) { Alarms.save(Main.this, schedule, muezzin); }
        @JavascriptInterface public void play(int type, int prayer) { AdhanService.play(Main.this, type, prayer, false); }
        @JavascriptInterface public void stop() { stopService(new Intent(Main.this, AdhanService.class)); }
        @JavascriptInterface public void later() { Alarms.test(Main.this, Alarms.ADHAN); }
        @JavascriptInterface public boolean canOverlay() {
            return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(Main.this);
        }
        /** يرجع false إذا الجهاز ما فيه صفحة لهذا الإذن. */
        @JavascriptInterface public boolean askOverlay() {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                return true;
            } catch (ActivityNotFoundException | SecurityException e) {
                return false;
            }
        }
    }

    static void soundEnded() {
        if (current != null) current.web.evaluateJavascript("window.soundEnded&&soundEnded()", null);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); // الأذان يشتغل بدون ضغط زر
        web.addJavascriptInterface(new Bridge(), "Native"); // الصفحة محلية فقط وما تفتح مواقع
        web.setSystemUiVisibility(FULL);
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        web.requestFocus();
        current = this;
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
    }

    @Override
    protected void onStop() {
        visible = false;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (current == this) current = null;
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        web.setSystemUiVisibility(FULL);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
