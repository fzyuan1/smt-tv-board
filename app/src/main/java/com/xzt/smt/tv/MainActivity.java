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
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SMT 周报看板 · 电视全屏壳
 *
 * 只做一件事：全屏加载线上报表页的「周报看板无人值守模式」(?kiosk=1)，
 * 并定时刷新以拉取最新发布的数据。网页自带 30 秒轮播与刷新后自动恢复全屏，
 * 本 APP 负责电视端的常驻、沉浸全屏、网络自恢复。
 *
 * 关键：站点用 cookie 鉴权（sharecode 只在主页 URL 上，资源靠 cookie 放行）。
 * 电视 WebView 有时不会自动保存/发送该 cookie，导致 CSS/JS/图片全部 403、
 * 页面退化成无样式的纯文本且显示旧缓存。加载前先手动取一次 cookie 并写入
 * CookieManager，确保每个资源请求都带鉴权。
 */
public class MainActivity extends Activity {

    private static final String TAG = "SMTTV";

    // 线上看板地址（?kiosk=1 让网页打开即进全屏轮播，无需遥控器点击）
    private static final String URL =
            "https://smt-report-xzt.app.workbuddy.host/?sharecode=3UGIYDPXMX&kiosk=1";
    private static final String HOST = "smt-report-xzt.app.workbuddy.host";

    /**
     * 每次请求追加时间戳破缓存。站点 HTML 只返回 Last-Modified、没有 Cache-Control，
     * 电视 WebView 会按启发式规则长期缓存旧页面（表现为重开还是上月的旧界面）。
     * URL 每次不同可同时绕过 WebView 本地缓存与平台边缘缓存，确保拿到最新代码和数据。
     */
    private static String buildUrl() {
        return URL + "&_t=" + System.currentTimeMillis();
    }

    // 定时刷新间隔：30 分钟（毫秒）
    private static final long REFRESH_INTERVAL_MS = 30L * 60 * 1000;

    // 网络断开时重试间隔：10 秒
    private static final long RETRY_INTERVAL_MS = 10L * 1000;

    private WebView webView;
    private TextView tvStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            Log.d(TAG, "定时刷新：重新加载最新报表数据");
            ensureCookieThenLoad();
            handler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };

    private final Runnable retryTask = new Runnable() {
        @Override
        public void run() {
            if (isNetworkAvailable()) {
                Log.d(TAG, "网络已恢复，重新加载");
                hideStatus();
                ensureCookieThenLoad();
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
            ensureCookieThenLoad();
        } else {
            showStatus("等待网络…");
            handler.postDelayed(retryTask, RETRY_INTERVAL_MS);
        }

        // 启动定时刷新
        handler.postDelayed(refreshTask, REFRESH_INTERVAL_MS);
    }

    /**
     * 先请求主页拿到鉴权 cookie 并写入 WebView，再加载页面。
     * 站点靠 cookie 放行 assets/*，电视 WebView 常因版本/隐私策略不自动保存该 cookie。
     */
    private void ensureCookieThenLoad() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                boolean ok = fetchAndInstallCookie();
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) {
                            webView.loadUrl(buildUrl());
                        }
                    }
                });
                if (!ok) Log.w(TAG, "cookie 预取未成功，仍尝试直接加载（可能资源 403）");
            }
        });
    }

    /** 用 HttpURLConnection GET 主页，把 Set-Cookie 解析出来写进 CookieManager。 */
    private boolean fetchAndInstallCookie() {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(buildUrl());
            conn = (HttpURLConnection) u.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setInstanceFollowRedirects(true);
            // 禁止 HttpURLConnection 使用响应缓存，cookie 预取必须拿到真实主页
            conn.setUseCaches(false);
            int code = conn.getResponseCode();
            String setCookie = conn.getHeaderField("Set-Cookie");
            Log.d(TAG, "cookie 预取 HTTP " + code + " setCookie=" + (setCookie == null ? "null" : "yes"));

            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            if (setCookie != null && setCookie.length() > 0) {
                // 服务器给的是 SameSite=None; Secure cookie，电视旧版 WebView 常拒绝保存，
                // 所以手动取 name=value 写入（不带 SameSite 属性，同站资源请求必带上）。
                String[] parts = setCookie.split(";");
                String nameValue = parts[0].trim();
                cm.setCookie("https://" + HOST + "/", nameValue);
            }
            // 顺带读取响应内容，确保连接被消费、cookie 落盘
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code < 400 ? conn.getInputStream() : conn.getErrorStream(), "UTF-8"));
            try { while (br.readLine() != null) { } } finally { br.close(); }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                cm.flush();
            }
            return code < 400;
        } catch (Exception e) {
            Log.w(TAG, "cookie 预取异常: " + e.getMessage());
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);                 // 轮播/图表依赖 JS
        s.setDomStorageEnabled(true);                 // 网页用 localStorage 记录播放相位
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        // 电视端强制走网络，避免旧缓存导致显示上月数据；数据随页面发布，取回即为最新
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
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

        // 启动即清 WebView 磁盘/内存缓存，防止上次残留的旧 index/app.js 被复用。
        // 只清缓存，不清 cookie —— cookie 是站点资源鉴权必需的，随后会重新预取。
        webView.clearCache(true);
        Log.d(TAG, "启动清缓存完成，CacheMode=LOAD_NO_CACHE");

        // 确保 cookie 从一开始就是开启的
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                hideStatus();
                // 页面加载完再强制隐藏一次系统栏，防止刷新后状态栏露出
                hideSystemUI();
                // 诊断：确认跑的是新版全屏看板（logcat 过滤 SMTTV 可核对缓存问题）
                view.evaluateJavascript(
                    "(function(){try{return JSON.stringify({kiosk:document.documentElement.classList.contains('wb-kiosk-on'),"
                            + "board:!!document.querySelector('.wb-board.wb-kiosk'),title:document.title});}"
                            + "catch(e){return 'ERR:'+e.message;}})()",
                    value -> Log.d(TAG, "页面状态: " + value));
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
        io.shutdownNow();
        super.onDestroy();
    }
}
