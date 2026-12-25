package com.microsoft.xal.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.browser.customtabs.CustomTabsIntent;

import com.microsoft.xal.logging.XalAuthDiagnostics;
import com.microsoft.xal.logging.XalLogger;

/**
 * Hardened XAL browser launcher running inside `:minecraft` process.
 * - Shares the exact process where `libminecraftpe.so` is loaded so JNI callbacks succeed.
 * - Falls back automatically from Custom Tabs to in-process `WebKitWebViewController` on error.
 * - Guarantees `urlOperationSucceeded` / `urlOperationFailed` / `urlOperationCanceled` is invoked
 *   so native XAL never hangs indefinitely on an unresolved `opId`.
 * - Logs only redacted stage/error metadata via `XalAuthDiagnostics`.
 */
public class BrowserLaunchActivity extends Activity {

    private static final String BROWSER_INFO_STATE_KEY = "BROWSER_INFO_STATE";
    private static final String CUSTOM_TABS_IN_PROGRESS_STATE_KEY = "CUSTOM_TABS_IN_PROGRESS_STATE";
    public static final String END_URL = "END_URL";
    public static final String IN_PROC_BROWSER = "IN_PROC_BROWSER";
    public static final String OPERATION_ID = "OPERATION_ID";
    private static final String OPERATION_ID_STATE_KEY = "OPERATION_ID_STATE";
    public static final String REQUEST_HEADER_KEYS = "REQUEST_HEADER_KEYS";
    public static final String REQUEST_HEADER_VALUES = "REQUEST_HEADER_VALUES";
    public static final int RESULT_FAILED = 8052;
    private static final String SHARED_BROWSER_USED_STATE_KEY = "SHARED_BROWSER_USED_STATE";
    public static final String SHOW_TYPE = "SHOW_TYPE";
    public static final String START_URL = "START_URL";
    public static final int WEB_KIT_WEB_VIEW_REQUEST = 8053;

    private final XalLogger mLogger = new XalLogger("BrowserLaunchActivity");
    private BrowserLaunchParameters mLaunchParameters = null;
    private long mOperationId = 0;
    private boolean mCustomTabsInProgress = false;
    private boolean mSharedBrowserUsed = false;
    private String mBrowserInfo = null;

    private enum WebResult {
        SUCCESS, FAIL, CANCEL
    }

    private static native void checkIsLoaded();
    private static native void urlOperationCanceled(long id, boolean shared, String info);
    private static native void urlOperationFailed(long id, boolean shared, String info);
    private static native void urlOperationSucceeded(long id, String url, boolean shared, String info);

    public enum ShowUrlType {
        Normal,
        CookieRemoval_DEPRECATED,
        CookieRemovalSkipIfSharedCredentials,
        NonAuthFlow;

        public static ShowUrlType fromInt(int i) {
            XalLogger log = new XalLogger("BrowserLaunchActivity.ShowUrlType");
            try {
                switch (i) {
                    case 0:
                        return Normal;
                    case 1:
                        log.Warning("Encountered unexpected show type, mapped to deprecated CookieRemoval_DEPRECATED");
                        return CookieRemoval_DEPRECATED;
                    case 2:
                        return CookieRemovalSkipIfSharedCredentials;
                    case 3:
                        return NonAuthFlow;
                    default:
                        log.Warning("Unexpected show type int value: " + i);
                        return null;
                }
            } finally {
                log.close();
            }
        }

        @Override
        public String toString() {
            switch (this) {
                case Normal:
                    return "Normal";
                case CookieRemoval_DEPRECATED:
                    return "CookieRemoval_DEPRECATED";
                case CookieRemovalSkipIfSharedCredentials:
                    return "CookieRemovalSkipIfSharedCredentials";
                case NonAuthFlow:
                    return "NonAuthFlow";
                default:
                    return "Unknown";
            }
        }
    }

    private static class BrowserLaunchParameters {
        public final String StartUrl;
        public final String EndUrl;
        public final String[] RequestHeaderKeys;
        public final String[] RequestHeaderValues;
        public final ShowUrlType ShowType;
        public final boolean UseInProcBrowser;

        public static BrowserLaunchParameters FromArgs(Bundle bundle) {
            String startUrl = bundle.getString(START_URL);
            String endUrl = bundle.getString(END_URL);
            String[] headerKeys = bundle.getStringArray(REQUEST_HEADER_KEYS);
            String[] headerValues = bundle.getStringArray(REQUEST_HEADER_VALUES);
            ShowUrlType showType = (ShowUrlType) bundle.getSerializable(SHOW_TYPE);
            boolean inProc = bundle.getBoolean(IN_PROC_BROWSER);

            if (startUrl == null || endUrl == null || headerKeys == null ||
                    headerValues == null || headerKeys.length != headerValues.length) {
                return null;
            }

            return new BrowserLaunchParameters(startUrl, endUrl, headerKeys, headerValues, showType, inProc);
        }

        private BrowserLaunchParameters(
                String start, String end, String[] keys,
                String[] values, ShowUrlType type, boolean useInProc) {

            XalLogger log = new XalLogger("BrowserLaunchParameters");
            try {
                this.StartUrl = start;
                this.EndUrl = end;
                this.RequestHeaderKeys = keys;
                this.RequestHeaderValues = values;
                this.ShowType = type;

                boolean forceInProc = useInProc;

                if (type == ShowUrlType.NonAuthFlow) {
                    log.Important("Forcing inProc browser for NonAuthFlow");
                    forceInProc = true;
                } else if (keys.length > 0) {
                    log.Important("Forcing inProc browser due to request headers");
                    forceInProc = true;
                }

                this.UseInProcBrowser = forceInProc;
            } finally {
                log.close();
            }
        }
    }

    public static void showUrl(long opId, Context context, String start, String end,
                               int showTypeInt, String[] headerKeys, String[] headerValues, boolean inProc) {
        XalLogger log = new XalLogger("BrowserLaunchActivity.showUrl()");
        try {
            log.Important("JNI call received.");

            if (start == null || end == null || start.isEmpty() || end.isEmpty()) {
                log.Error("Invalid start or end URL.");
                XalAuthDiagnostics.record(context, "BrowserLaunch", 0, "INVALID_URL", 0L);
                safeFail(opId, false, "INVALID_URL");
                return;
            }

            ShowUrlType type = ShowUrlType.fromInt(showTypeInt);
            if (type == null) {
                log.Error("Unrecognized show type: " + showTypeInt);
                XalAuthDiagnostics.record(context, "BrowserLaunch", 0, "INVALID_SHOW_TYPE", 0L);
                safeFail(opId, false, "INVALID_SHOW_TYPE");
                return;
            }

            if (headerKeys == null || headerValues == null || headerKeys.length != headerValues.length) {
                log.Error("Header key/value length mismatch.");
                XalAuthDiagnostics.record(context, "BrowserLaunch", 0, "HEADER_MISMATCH", 0L);
                safeFail(opId, false, "HEADER_MISMATCH");
                return;
            }

            XalAuthDiagnostics.record(context, "Microsoft OAuth", 0, "showUrl_start", 0L);

            Intent i = new Intent(context, BrowserLaunchActivity.class);
            Bundle b = new Bundle();
            b.putLong(OPERATION_ID, opId);
            b.putString(START_URL, start);
            b.putString(END_URL, end);
            b.putSerializable(SHOW_TYPE, type);
            b.putStringArray(REQUEST_HEADER_KEYS, headerKeys);
            b.putStringArray(REQUEST_HEADER_VALUES, headerValues);
            b.putBoolean(IN_PROC_BROWSER, inProc);

            i.putExtras(b);
            if (!(context instanceof Activity)) {
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(i);
        } catch (Throwable t) {
            log.Error("Failed to start BrowserLaunchActivity: " + t.getClass().getSimpleName());
            XalAuthDiagnostics.record(context, "BrowserLaunch", 0, "START_ERR_" + t.getClass().getSimpleName(), 0L);
            safeFail(opId, false, t.getClass().getSimpleName());
        } finally {
            log.close();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLogger.Important("onCreate()");

        if (!checkNativeCodeLoaded()) {
            mLogger.Warning("Native code not loaded — aborting auth operation cleanly.");
            XalAuthDiagnostics.record(getApplicationContext(), "BrowserLaunch", 0, "NATIVE_NOT_LOADED", 0L);
            // If launched outside :minecraft somehow, fail gracefully without relaunching loop
            finish();
            return;
        }

        if (savedInstanceState != null) {
            mLogger.Important("Restoring saved state");
            mOperationId = savedInstanceState.getLong(OPERATION_ID_STATE_KEY);
            mCustomTabsInProgress = savedInstanceState.getBoolean(CUSTOM_TABS_IN_PROGRESS_STATE_KEY);
            mSharedBrowserUsed = savedInstanceState.getBoolean(SHARED_BROWSER_USED_STATE_KEY);
            mBrowserInfo = savedInstanceState.getString(BROWSER_INFO_STATE_KEY);
            return;
        }

        Bundle extras = getIntent() != null ? getIntent().getExtras() : null;
        if (extras != null) {
            mOperationId = extras.getLong(OPERATION_ID, 0L);
            mLaunchParameters = BrowserLaunchParameters.FromArgs(extras);
            if (mLaunchParameters == null || mOperationId == 0) {
                mLogger.Error("Invalid args, failing operation");
                XalAuthDiagnostics.record(getApplicationContext(), "BrowserLaunch", 0, "INVALID_ARGS", 0L);
                finishOperation(WebResult.FAIL, null);
                return;
            }
        } else if (getIntent() != null && getIntent().getData() != null) {
            mLogger.Error("Unexpected intent data without active opId.");
            XalAuthDiagnostics.record(getApplicationContext(), "Redirect URI", 0, "NO_ACTIVE_OP", 0L);
            finishOperation(WebResult.FAIL, null);
        } else {
            mLogger.Error("Unexpected intent, failing.");
            finishOperation(WebResult.FAIL, null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mLogger.Important("onResume()");

        if (!mCustomTabsInProgress && mLaunchParameters != null) {
            BrowserLaunchParameters params = mLaunchParameters;
            mLaunchParameters = null;
            startAuthSession(params);
        } else if (mCustomTabsInProgress) {
            mCustomTabsInProgress = false;
            Uri data = getIntent() != null ? getIntent().getData() : null;
            if (data != null && !data.toString().isEmpty()) {
                XalAuthDiagnostics.record(getApplicationContext(), "Redirect URI", 0, null, 0L);
                finishOperation(WebResult.SUCCESS, data.toString());
            } else {
                XalAuthDiagnostics.record(getApplicationContext(), "Custom Tabs", 0, "CANCELLED_OR_NO_REDIRECT", 0L);
                finishOperation(WebResult.CANCEL, null);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        mLogger.Important("Saving instance state");
        out.putLong(OPERATION_ID_STATE_KEY, mOperationId);
        out.putBoolean(CUSTOM_TABS_IN_PROGRESS_STATE_KEY, mCustomTabsInProgress);
        out.putBoolean(SHARED_BROWSER_USED_STATE_KEY, mSharedBrowserUsed);
        out.putString(BROWSER_INFO_STATE_KEY, mBrowserInfo);
    }

    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        mLogger.Important("onNewIntent()");
        setIntent(intent);
        // Handle redirect arriving while activity is already alive
        if (mOperationId != 0 && intent != null && intent.getData() != null) {
            mCustomTabsInProgress = false;
            String url = intent.getData().toString();
            if (!url.isEmpty()) {
                XalAuthDiagnostics.record(getApplicationContext(), "Redirect URI", 0, null, 0L);
                finishOperation(WebResult.SUCCESS, url);
            }
        }
    }

    @Override
    protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        mLogger.Important("onActivityResult() res=" + resCode);
        if (reqCode == WEB_KIT_WEB_VIEW_REQUEST) {
            if (mOperationId == 0) {
                return;
            }
            if (resCode == RESULT_OK && data != null) {
                String resultUrl = data.getStringExtra(WebKitWebViewController.RESPONSE_KEY);
                if (resultUrl != null && !resultUrl.isEmpty()) {
                    XalAuthDiagnostics.record(getApplicationContext(), "AuthComplete", 200, null, 0L);
                    finishOperation(WebResult.SUCCESS, resultUrl);
                    return;
                }
            } else if (resCode == RESULT_CANCELED) {
                XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "USER_CANCELLED", 0L);
                finishOperation(WebResult.CANCEL, null);
                return;
            }
            XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "RESULT_" + resCode, 0L);
            finishOperation(WebResult.FAIL, null);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && mOperationId != 0) {
            finishOperation(WebResult.CANCEL, null);
        }
    }

    private void startAuthSession(BrowserLaunchParameters params) {
        BrowserSelectionResult selection = BrowserSelector.selectBrowser(getApplicationContext(), params.UseInProcBrowser);
        mBrowserInfo = selection.toString();

        if (selection.packageName() == null) {
            XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "selected", 0L);
            startWebView(params.StartUrl, params.EndUrl, params.ShowType, params.RequestHeaderKeys, params.RequestHeaderValues);
        } else {
            XalAuthDiagnostics.record(getApplicationContext(), "Custom Tabs", 0, selection.packageName(), 0L);
            startCustomTabsInBrowser(selection.packageName(), params);
        }
    }

    private void startCustomTabsInBrowser(String pkg, BrowserLaunchParameters params) {
        if (params.ShowType == ShowUrlType.CookieRemovalSkipIfSharedCredentials) {
            finishOperation(WebResult.SUCCESS, params.EndUrl);
            return;
        }

        try {
            mCustomTabsInProgress = true;
            mSharedBrowserUsed = true;

            CustomTabsIntent.Builder builder = new CustomTabsIntent.Builder();
            builder.setShowTitle(true);
            CustomTabsIntent tabs = builder.build();
            tabs.intent.setPackage(pkg);
            tabs.intent.setData(Uri.parse(params.StartUrl));
            startActivity(tabs.intent);
        } catch (Throwable t) {
            mCustomTabsInProgress = false;
            mSharedBrowserUsed = false;
            XalAuthDiagnostics.record(getApplicationContext(), "Custom Tabs", 0, "FALLBACK_WEBVIEW_" + t.getClass().getSimpleName(), 0L);
            startWebView(params.StartUrl, params.EndUrl, params.ShowType, params.RequestHeaderKeys, params.RequestHeaderValues);
        }
    }

    private void startWebView(String start, String end, ShowUrlType type, String[] keys, String[] values) {
        try {
            mSharedBrowserUsed = false;
            Intent intent = new Intent(getApplicationContext(), WebKitWebViewController.class);
            Bundle b = new Bundle();
            b.putString(START_URL, start);
            b.putString(END_URL, end);
            b.putSerializable(SHOW_TYPE, type);
            b.putStringArray(REQUEST_HEADER_KEYS, keys);
            b.putStringArray(REQUEST_HEADER_VALUES, values);
            intent.putExtras(b);
            startActivityForResult(intent, WEB_KIT_WEB_VIEW_REQUEST);
        } catch (Throwable t) {
            XalAuthDiagnostics.record(getApplicationContext(), "WebView", 0, "LAUNCH_ERR_" + t.getClass().getSimpleName(), 0L);
            finishOperation(WebResult.FAIL, null);
        }
    }

    private void finishOperation(WebResult result, String finalUrl) {
        long opId = mOperationId;
        mOperationId = 0;

        String safeInfo = (mBrowserInfo != null && !mBrowserInfo.isEmpty()) ? mBrowserInfo : "WK-unknown::0";
        if (opId != 0) {
            try {
                switch (result) {
                    case SUCCESS:
                        if (finalUrl != null && !finalUrl.isEmpty()) {
                            XalAuthDiagnostics.record(getApplicationContext(), "XAL_CALLBACK", 200, "SUCCESS_shared=" + mSharedBrowserUsed, 0L);
                            urlOperationSucceeded(opId, finalUrl, mSharedBrowserUsed, safeInfo);
                        } else {
                            XalAuthDiagnostics.record(getApplicationContext(), "XAL_CALLBACK", 0, "FAIL_EMPTY_URL", 0L);
                            urlOperationFailed(opId, mSharedBrowserUsed, safeInfo);
                        }
                        break;
                    case CANCEL:
                        XalAuthDiagnostics.record(getApplicationContext(), "XAL_CALLBACK", 0, "CANCEL_shared=" + mSharedBrowserUsed, 0L);
                        urlOperationCanceled(opId, mSharedBrowserUsed, safeInfo);
                        break;
                    case FAIL:
                        XalAuthDiagnostics.record(getApplicationContext(), "XAL_CALLBACK", 0, "FAIL_shared=" + mSharedBrowserUsed, 0L);
                        urlOperationFailed(opId, mSharedBrowserUsed, safeInfo);
                        break;
                }
            } catch (Throwable t) {
                XalAuthDiagnostics.record(getApplicationContext(), "XAL_CALLBACK", 0, "JNI_ERR_" + t.getClass().getSimpleName(), 0L);
                mLogger.Error("Native XAL callback failed: " + t.getClass().getSimpleName());
            }
        }

        if (!isFinishing()) {
            finish();
        }
    }

    private static void safeFail(long opId, boolean shared, String info) {
        if (opId == 0) return;
        try {
            urlOperationFailed(opId, shared, (info != null && !info.isEmpty()) ? info : "WK-error::0");
        } catch (Throwable ignored) {
        }
    }

    private boolean checkNativeCodeLoaded() {
        try {
            checkIsLoaded();
            return true;
        } catch (UnsatisfiedLinkError e) {
            mLogger.Error("Native code not loaded");
            XalAuthDiagnostics.record(getApplicationContext(), "BrowserLaunch", 0, "NATIVE_NOT_LOADED", 0L);
            return false;
        }
    }
}