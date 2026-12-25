package com.microsoft.xal.browser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.microsoft.xal.logging.XalAuthDiagnostics;
import com.microsoft.xal.logging.XalLogger;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Hardened in-process OAuth WebView controller for Microsoft / Xbox Live sign-in.
 * - Enables DOM Storage & hardware acceleration (required by modern login.live.com JS).
 * - Handles both API 24+ WebResourceRequest and legacy URL overrides.
 * - Adds 30s load timeout, HTTP/SSL/network/renderer error recovery with Retry & Cancel UI.
 * - Displays real Russian/English auth stage status without fake loading spinners.
 * - Logs only redacted diagnostics via XalAuthDiagnostics (never passwords, codes, or tokens).
 */
public class WebKitWebViewController extends Activity {
    public static final String END_URL = "END_URL";
    public static final String REQUEST_HEADER_KEYS = "REQUEST_HEADER_KEYS";
    public static final String REQUEST_HEADER_VALUES = "REQUEST_HEADER_VALUES";
    public static final String RESPONSE_KEY = "RESPONSE";
    public static final int RESULT_FAILED = 8054;
    public static final String SHOW_TYPE = "SHOW_TYPE";
    public static final String START_URL = "START_URL";

    private static final long PAGE_TIMEOUT_MS = 30_000L;

    private final XalLogger mLogger = new XalLogger("WebKitWebViewController");
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private WebView mWebView;
    private ProgressBar mProgressBar;
    private TextView mStatusText;
    private LinearLayout mErrorOverlay;
    private TextView mErrorTitle;
    private TextView mErrorBody;

    private String mStartUrl = "";
    private String mEndUrl = "";
    private Map<String, String> mHeaders = new HashMap<>();
    private long mLoadStartedMs = 0L;
    private boolean mFlowCompleted = false;
    private boolean mRussian = false;

    private final Runnable mTimeoutRunnable = new Runnable() {
        @Override
        public void run() {
            if (mFlowCompleted || isFinishing()) return;
            long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
            XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "TIMEOUT_30S", elapsed);
            try {
                if (mWebView != null) mWebView.stopLoading();
            } catch (Throwable ignored) {
            }
            showError(
                    mRussian ? "Тайм-аут подключения" : "Connection timed out",
                    mRussian ? "Сервер Microsoft не ответил за 30 секунд. Проверьте интернет и попробуйте снова."
                            : "Microsoft did not respond within 30 seconds. Check your connection and retry."
            );
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLogger.Important("onCreate()");
        mRussian = "ru".equalsIgnoreCase(Locale.getDefault().getLanguage());

        Bundle extras = getIntent().getExtras();
        if (extras == null) {
            failAndFinish("No extras provided");
            return;
        }

        mStartUrl = extras.getString(START_URL, "");
        mEndUrl = extras.getString(END_URL, "");
        if (mStartUrl.isEmpty() || mEndUrl.isEmpty()) {
            failAndFinish("Invalid start or end URL");
            return;
        }

        String[] headerKeys = extras.getStringArray(REQUEST_HEADER_KEYS);
        String[] headerValues = extras.getStringArray(REQUEST_HEADER_VALUES);

        if (headerKeys == null || headerValues == null || headerKeys.length != headerValues.length) {
            failAndFinish("Request header key/value arrays have different lengths");
            return;
        }

        BrowserLaunchActivity.ShowUrlType showType =
                (BrowserLaunchActivity.ShowUrlType) extras.getSerializable(SHOW_TYPE);

        if (showType == BrowserLaunchActivity.ShowUrlType.CookieRemoval_DEPRECATED
                || showType == BrowserLaunchActivity.ShowUrlType.CookieRemovalSkipIfSharedCredentials) {
            mLogger.Important("Cookie removal requested. Deleting cookies...");
            XalAuthDiagnostics.record(getApplicationContext(), "CookieCleanup", 0, "ok", 0L);
            for (String domain : new String[]{
                    "login.live.com", "account.live.com", "live.com",
                    "xboxlive.com", "sisu.xboxlive.com", "microsoft.com", "account.microsoft.com"}) {
                deleteCookies(domain, true);
            }

            mFlowCompleted = true;
            Intent intent = new Intent();
            intent.putExtra(RESPONSE_KEY, mEndUrl);
            setResult(Activity.RESULT_OK, intent);
            finish();
            return;
        }

        mHeaders = new HashMap<>();
        for (int i = 0; i < headerKeys.length; i++) {
            String key = headerKeys[i];
            String value = headerValues[i];
            if (key == null || key.isEmpty() || value == null || value.isEmpty()) {
                failAndFinish("Received null or empty request header");
                return;
            }
            mHeaders.put(key, value);
        }

        buildUi();
        configureWebView();
        startLoad();
    }

    private void buildUi() {
        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padV = (int) (10 * density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#101214"));

        // Compact matte top bar showing real auth stage
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#181B1F"));
        topBar.setPadding(padH, padV, padH, padV);

        mStatusText = new TextView(this);
        mStatusText.setText(mRussian ? "Подключение к Microsoft…" : "Connecting to Microsoft…");
        mStatusText.setTextColor(Color.parseColor("#F1F5F4"));
        mStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(mStatusText, statusLp);

        Button cancelBtn = new Button(this);
        cancelBtn.setText(mRussian ? "Отмена" : "Cancel");
        cancelBtn.setTextColor(Color.parseColor("#D1D5DB"));
        cancelBtn.setBackgroundColor(Color.TRANSPARENT);
        cancelBtn.setAllCaps(false);
        cancelBtn.setOnClickListener(v -> cancelAndFinish());
        topBar.addView(cancelBtn);

        root.addView(topBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mProgressBar.setMax(100);
        mProgressBar.setProgress(5);
        root.addView(mProgressBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (3 * density)));

        FrameLayout content = new FrameLayout(this);
        mWebView = new WebView(this);
        content.addView(mWebView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Clean error overlay with Retry & Cancel (hidden unless error/timeout occurs)
        mErrorOverlay = new LinearLayout(this);
        mErrorOverlay.setOrientation(LinearLayout.VERTICAL);
        mErrorOverlay.setGravity(Gravity.CENTER);
        mErrorOverlay.setBackgroundColor(Color.parseColor("#F2101214"));
        mErrorOverlay.setPadding((int) (24 * density), (int) (24 * density), (int) (24 * density), (int) (24 * density));
        mErrorOverlay.setVisibility(View.GONE);

        mErrorTitle = new TextView(this);
        mErrorTitle.setTextColor(Color.parseColor("#F87171"));
        mErrorTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        mErrorTitle.setGravity(Gravity.CENTER);
        mErrorOverlay.addView(mErrorTitle);

        mErrorBody = new TextView(this);
        mErrorBody.setTextColor(Color.parseColor("#D1D5DB"));
        mErrorBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        mErrorBody.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = (int) (10 * density);
        bodyLp.bottomMargin = (int) (20 * density);
        mErrorOverlay.addView(mErrorBody, bodyLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);

        Button retryBtn = new Button(this);
        retryBtn.setText(mRussian ? "Повторить" : "Retry");
        retryBtn.setTextColor(Color.parseColor("#041C0E"));
        retryBtn.setBackgroundColor(Color.parseColor("#27AE60"));
        retryBtn.setAllCaps(false);
        retryBtn.setOnClickListener(v -> startLoad());
        btnRow.addView(retryBtn);

        Button closeBtn = new Button(this);
        closeBtn.setText(mRussian ? "Закрыть" : "Close");
        closeBtn.setTextColor(Color.parseColor("#E5E7EB"));
        closeBtn.setBackgroundColor(Color.parseColor("#262B32"));
        closeBtn.setAllCaps(false);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = (int) (12 * density);
        closeBtn.setOnClickListener(v -> cancelAndFinish());
        btnRow.addView(closeBtn, closeLp);

        mErrorOverlay.addView(btnRow);
        content.addView(mErrorOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings settings = mWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(mWebView, true);
        } catch (Throwable ignored) {
        }

        mWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (mProgressBar != null) {
                    mProgressBar.setProgress(newProgress);
                    mProgressBar.setVisibility(newProgress >= 100 ? View.INVISIBLE : View.VISIBLE);
                }
            }
        });

        mWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                if (matchesEndUrl(url)) {
                    completeWithUrl(url);
                    return;
                }
                updateStageForUrl(url);
                scheduleTimeout();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null && !url.isEmpty() && !url.startsWith("about:blank")) {
                    cancelTimeout();
                }
                if (matchesEndUrl(url)) {
                    completeWithUrl(url);
                    return;
                }
                long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
                String stage = XalAuthDiagnostics.classifyStage(url);
                if (stage != null) {
                    XalAuthDiagnostics.record(getApplicationContext(), stage, 200, null, elapsed);
                }
                view.requestFocus(WebView.FOCUS_DOWN);
                view.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
                view.evaluateJavascript(
                        "if (typeof window.__xal__performAccessibilityFocus === 'function') { window.__xal__performAccessibilityFocus(); }",
                        null
                );
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                return handleRedirectIfMatched(url);
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleRedirectIfMatched(url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request == null || !request.isForMainFrame()) return;
                String reqUrl = request.getUrl() != null ? request.getUrl().toString() : "";
                if (matchesEndUrl(reqUrl)) {
                    completeWithUrl(reqUrl);
                    return;
                }
                cancelTimeout();
                long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
                String desc = error != null ? (error.getErrorCode() + ":" + error.getDescription()) : "network_error";
                XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, desc, elapsed);
                showError(
                        mRussian ? "Ошибка сети" : "Network error",
                        mRussian ? "Не удалось загрузить страницу входа Microsoft (" + desc + ")."
                                : "Could not load Microsoft sign-in page (" + desc + ")."
                );
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                if (request == null || !request.isForMainFrame()) return;
                int code = errorResponse != null ? errorResponse.getStatusCode() : 0;
                if (code < 400) return;
                long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
                String stage = XalAuthDiagnostics.classifyStage(request.getUrl() != null ? request.getUrl().toString() : "");
                XalAuthDiagnostics.record(getApplicationContext(), stage != null ? stage : "WebView", code, "HTTP_" + code, elapsed);
                if (code >= 500 || code == 400 || code == 403) {
                    cancelTimeout();
                    showError(
                            (mRussian ? "Ошибка сервера (HTTP " : "Server error (HTTP ") + code + ")",
                            mRussian ? "Сервер Microsoft вернул ошибку HTTP " + code + ". Попробуйте повторить вход."
                                    : "Microsoft returned HTTP " + code + ". Please try signing in again."
                    );
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                cancelTimeout();
                long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
                int primary = error != null ? error.getPrimaryError() : -1;
                XalAuthDiagnostics.record(getApplicationContext(), "WebViewSSL", 0, "SSL_" + primary, elapsed);
                showError(
                        mRussian ? "Ошибка защищённого соединения (SSL)" : "Secure connection error (SSL)",
                        mRussian ? "Не удалось проверить сертификат Microsoft. Проверьте дату/время на устройстве и сеть."
                                : "Could not verify Microsoft certificate. Check device date/time and network."
                );
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                cancelTimeout();
                XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "RENDERER_GONE", 0L);
                destroyWebViewSafely();
                failAndFinish("WebView renderer process terminated");
                return true;
            }
        });
    }

    private void startLoad() {
        if (mWebView == null) {
            failAndFinish("WebView unavailable");
            return;
        }
        mErrorOverlay.setVisibility(View.GONE);
        mWebView.setVisibility(View.VISIBLE);
        mLoadStartedMs = SystemClock.elapsedRealtime();
        mStatusText.setText(mRussian ? "Подключение к Microsoft…" : "Connecting to Microsoft…");
        XalAuthDiagnostics.record(getApplicationContext(), "Microsoft OAuth", 0, "ok", 0L);
        scheduleTimeout();
        if (mHeaders.isEmpty()) {
            mWebView.loadUrl(mStartUrl);
        } else {
            mWebView.loadUrl(mStartUrl, mHeaders);
        }
    }

    private boolean handleRedirectIfMatched(String url) {
        if (url == null || url.isEmpty()) return false;
        if (!matchesEndUrl(url)) {
            updateStageForUrl(url);
            return false;
        }
        completeWithUrl(url);
        return true;
    }

    private boolean matchesEndUrl(String url) {
        if (url == null || url.isEmpty() || mEndUrl == null || mEndUrl.isEmpty()) return false;
        if (url.startsWith(mEndUrl)) return true;
        try {
            Uri candidate = Uri.parse(url);
            Uri target = Uri.parse(mEndUrl);
            String cs = candidate.getScheme();
            String ts = target.getScheme();
            String ch = candidate.getHost();
            String th = target.getHost();
            if (cs != null && ts != null && ch != null && th != null
                    && cs.equalsIgnoreCase(ts) && ch.equalsIgnoreCase(th)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void completeWithUrl(String url) {
        if (mFlowCompleted) return;
        mFlowCompleted = true;
        cancelTimeout();
        long elapsed = SystemClock.elapsedRealtime() - mLoadStartedMs;
        String errTag = null;
        if (url.contains("error=")) {
            try {
                Uri parsed = Uri.parse(url);
                String qErr = parsed.getQueryParameter("error");
                if (qErr == null && parsed.getFragment() != null) {
                    qErr = Uri.parse("http://localhost/?" + parsed.getFragment()).getQueryParameter("error");
                }
                errTag = qErr != null ? "oauth_" + qErr : "oauth_error";
            } catch (Throwable ignored) {
                errTag = "oauth_error";
            }
        }
        XalAuthDiagnostics.record(getApplicationContext(), "Redirect URI", 0, errTag, elapsed);
        if (mStatusText != null) {
            mStatusText.setText(mRussian ? "Завершение входа…" : "Completing sign-in…");
        }
        mLogger.Important("Found end URL, finishing flow.");
        mLogger.Flush();
        Intent intent = new Intent();
        intent.putExtra(RESPONSE_KEY, url);
        setResult(Activity.RESULT_OK, intent);
        finish();
    }

    private void updateStageForUrl(String url) {
        if (mStatusText == null) return;
        String stage = XalAuthDiagnostics.classifyStage(url);
        if ("Xbox Live Auth".equals(stage) || "XSTS Token".equals(stage)) {
            mStatusText.setText(mRussian ? "Проверка Xbox Live…" : "Verifying Xbox Live…");
        } else if ("Xbox Profile".equals(stage) || "Minecraft Profile".equals(stage)) {
            mStatusText.setText(mRussian ? "Получение профиля…" : "Fetching profile…");
        } else {
            mStatusText.setText(mRussian ? "Подключение к Microsoft…" : "Connecting to Microsoft…");
        }
    }

    private void showError(String title, String body) {
        if (mErrorOverlay == null) return;
        mErrorTitle.setText(title);
        mErrorBody.setText(body);
        mStatusText.setText(title);
        if (mWebView != null) {
            mWebView.setVisibility(View.INVISIBLE);
        }
        mErrorOverlay.setVisibility(View.VISIBLE);
    }

    private void scheduleTimeout() {
        mHandler.removeCallbacks(mTimeoutRunnable);
        mHandler.postDelayed(mTimeoutRunnable, PAGE_TIMEOUT_MS);
    }

    private void cancelTimeout() {
        mHandler.removeCallbacks(mTimeoutRunnable);
    }

    private void cancelAndFinish() {
        if (mFlowCompleted) return;
        mFlowCompleted = true;
        cancelTimeout();
        XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "USER_CANCELLED", 0L);
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    private void failAndFinish(String message) {
        mFlowCompleted = true;
        cancelTimeout();
        mLogger.Error("onCreate() " + message);
        mLogger.Flush();
        XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, message, 0L);
        setResult(RESULT_FAILED);
        finish();
    }

    private void destroyWebViewSafely() {
        WebView wv = mWebView;
        mWebView = null;
        if (wv == null) return;
        try {
            wv.stopLoading();
            wv.setWebViewClient(new WebViewClient());
            wv.setWebChromeClient(null);
            if (wv.getParent() instanceof ViewGroup parent) {
                parent.removeView(wv);
            }
            wv.destroy();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        cancelTimeout();
        destroyWebViewSafely();
        super.onDestroy();
    }

    private void deleteCookies(String domain, boolean httpsOnly) {
        try {
            CookieManager cookieManager = CookieManager.getInstance();
            String base = (httpsOnly ? "https://" : "http://") + domain;
            String cookie = cookieManager.getCookie(base);
            boolean hadCookies = false;

            if (cookie != null) {
                String[] pairs = cookie.split(";");
                for (String pair : pairs) {
                    String name = pair.split("=")[0].trim();
                    if (name.isEmpty()) continue;

                    String cookieStr;
                    if (name.startsWith("__Host-")) {
                        cookieStr = name + "=;Secure;Path=/";
                    } else if (name.startsWith("__Secure-")) {
                        cookieStr = name + "=;Secure;Domain=" + domain + ";Path=/";
                    } else {
                        cookieStr = name + "=;Domain=" + domain + ";Path=/";
                    }
                    cookieManager.setCookie(base, cookieStr);
                }
                hadCookies = pairs.length > 0;
            }

            if (hadCookies) {
                mLogger.Information("Deleted cookies for " + domain);
            } else {
                mLogger.Information("No cookies found for " + domain);
            }
            cookieManager.flush();
        } catch (Throwable ignored) {
        }
    }
}