package com.joshua.robotcontroller;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Robot Controller: one full-screen WebView that shows assets/index.html.
 * The page does all the work (Firebase commands + status, camera view).
 * This class only hosts it, keeps the screen on, lets the page use the microphone (after Android asks you),
 * and tells the page when the app is hidden (the page then stops driving, the microphone, the camera and the status stream).
 */
public class MainActivity extends Activity {

    private static final String CLASSIC_URL = "file:///android_asset/index.html";
    private static final String GAME_URL = "file:///android_asset/game.html";      // v2.4: experimental landscape "game mode"
    private static final int BG = 0xFF0A0E15;

    private static final int REQ_MIC = 7;

    private WebView web;
    private PermissionRequest pendingMic;                // v2: the page's microphone request, waiting for Android's answer
    private boolean gameUi = false;                      // v2.4: true = game mode (landscape, full screen)

    /** v2.4: the pages call AndroidApp.setUi("game" | "classic") to switch screens. */
    public class Bridge {
        @JavascriptInterface
        public void setUi(final String ui) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { applyUi("game".equals(ui), true); }
            });
        }
    }

    private void applyUi(boolean game, boolean save) {
        if (save) getSharedPreferences("robot", MODE_PRIVATE).edit().putString("ui", game ? "game" : "classic").apply();
        if (game == gameUi && !save) return;
        gameUi = game;
        setRequestedOrientation(game ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        setFullScreen(game);
    }

    @SuppressWarnings("deprecation")
    private void setFullScreen(boolean on) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            if (on) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                c.show(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(on
                    ? (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                       | View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
                    : View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && gameUi) setFullScreen(true);     // full screen comes back after a permission dialog or the notification shade
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);   // controller: never dim while driving

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        web = new WebView(this);
        web.setBackgroundColor(BG);
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Android 15 draws apps edge to edge: keep the page out from under the status bar and the navigation bar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return WindowInsets.CONSUMED;
                }
            });
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);                                  // settings are saved in localStorage
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);  // http camera stream
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);

        web.setWebChromeClient(new WebChromeClient() {
            // v2: the page asks for the microphone (TALK button) -> ask Android for permission first, then allow the page
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                boolean wantsMic = false;
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) wantsMic = true;
                }
                if (!wantsMic) { request.deny(); return; }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    pendingMic = request;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                }
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("file".equals(uri.getScheme())) return false;     // our own page
                try {                                                  // any other link opens in the browser
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        web.addJavascriptInterface(new Bridge(), "AndroidApp");

        setContentView(root);
        SharedPreferences prefs = getSharedPreferences("robot", MODE_PRIVATE);
        boolean game = "game".equals(prefs.getString("ui", "classic"));
        gameUi = !game;                                  // forces applyUi to set the orientation the first time
        applyUi(game, false);
        web.loadUrl(game ? GAME_URL : CLASSIC_URL);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_MIC || pendingMic == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            pendingMic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        } else {
            pendingMic.deny();
        }
        pendingMic = null;
    }

    @Override
    protected void onPause() {
        // let the page stop manual driving first, then pause the WebView
        web.evaluateJavascript("window.appPaused && window.appPaused();", null);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.evaluateJavascript("window.appResumed && window.appResumed();", null);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // the page closes the settings sheet first; otherwise the app closes
        web.evaluateJavascript("(window.handleBack && window.handleBack()) ? 'yes' : 'no'", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null || !value.contains("yes")) finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.evaluateJavascript("window.appPaused && window.appPaused();", null);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
