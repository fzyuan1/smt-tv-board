package com.xzt.smt.tv;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import android.widget.Toast;

/**
 * SMT 周报看板 · 电视全屏壳
 *
 * 只做一件事：全屏加载线上报表页的「周报看板无人值守模式」(?kiosk=1)，
 * 并定时刷新以拉取最新发布的数据。网页自带 30 秒轮播与刷新后自动恢复全屏，
 * 本 APP 负责电视端的常驻、沉浸全屏、网络自恢复。
 */
public class MainActivity extends Activity {

    private static final String TAG = "SMTTV";

    // 线上看板地址（?kiosk=1 让网页打开即进全屏轮播，无需遥控器点击）
    private static final String URL =
            "https://smt-report-xzt.app.workbuddy.host/?sharecode=3UGIYDPXMX&kiosk=1";

    // 定时刷新间隔：30 分钟（毫秒）
    private static final long REFRESH_INTERVAL_MS = 30L * 60 * 1000;

    // 网络断开时重试间隔：10 秒
    private static final long RETRY_INTERVAL_MS = 10L * 1000;

    private WebView webView;
    private TextView tvStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            Log.d(TAG, "定时刷新：重新加载最新报表数据");
            webView.reload();
            handler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };

    private final Runnable retryTask = new Runnable() {
        @Override
        public void run() {
            if (isNetworkAvailable()) {
                Log.d(TAG, "网络已恢复，重新加载");
                hideStatus();
                webView.reload();
            } else {
                handler.postDelayed(this, RETRY_INTERVAL_MS);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 屏幕常亮，防止电视息屏
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        setContentView(R.layout.activity_main);
        webView = findViewById(R.id.webview);
        tvStatus = findViewById(R.id.tvStatus);

        configureWebView();
        hideSystemUI();

        if (isNetworkAvailable()) {
            webView.loadUrl(URL);
        } else {
            showStatus("等待网络…");
            handler.postDelayed(retryTask, RETRY_INTERVAL_MS);
        }

        // 启动定时刷新
        handler.postDelayed(refreshTask, REFRESH_INTERVAL_MS);
    }

    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);                 // 轮播/图表依赖 JS
        s.setDomStorageEnabled(true);                 // 网页用 localStorage 记录播放相位
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);     // 走缓存策略，发布后 builtAt 变化会强制取新数据
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);                   // 让页面按桌面宽度渲染，适配电视大屏
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        s.setUserAgentString(s.getUserAgentString() + " SMTTV/1.0 (Kiosk)");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                hideStatus();
                // 页面加载完再强制隐藏一次系统栏，防止刷新后状态栏露出
                hideSystemUI();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                // 主页加载失败：显示提示并等待网络恢复
                if (req != null && req.isForMainFrame()) {
                    showStatus("连接失败，正在重试…");
                    handler.removeCallbacks(retryTask);
                    handler.postDelayed(retryTask, RETRY_INTERVAL_MS);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient());
        // 长按不弹文本选择/菜单，避免遥控器误操作打断全屏
        webView.setOnLongClickListener(v -> true);
    }

    /** 沉浸全屏：隐藏状态栏、导航栏，电视上不留白边 */
    private void hideSystemUI() {
        View decor = getWindow().getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        }
        decor.setSystemUiVisibility(flags);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo info = cm.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    private void showStatus(String text) {
        tvStatus.setText(text);
        tvStatus.setVisibility(View.VISIBLE);
    }

    private void hideStatus() {
        tvStatus.setVisibility(View.GONE);
    }

    /**
     * 遥控器按键：屏蔽返回键退出（避免误触回到桌面）；
     * 连按 4 次返回键才退出，方便维护时手动退出。
     */
    private int backPressCount = 0;
    private final Runnable resetBackCount = () -> backPressCount = 0;

    @Override
    public void onBackPressed() {
        backPressCount++;
        handler.removeCallbacks(resetBackCount);
        handler.postDelayed(resetBackCount, 3000);
        if (backPressCount >= 4) {
            super.onBackPressed();
        } else {
            Toast.makeText(this, "再按 " + (4 - backPressCount) + " 次退出看板", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 屏蔽菜单键，防止弹出系统菜单
        if (keyCode == KeyEvent.KEYCODE_MENU) return true;
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(refreshTask);
        handler.removeCallbacks(retryTask);
        handler.removeCallbacks(resetBackCount);
        super.onDestroy();
    }
}
