package com.microsoft.applications.events;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.provider.Settings;
import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;

/**
 * @author <a href="https://github.com/RadiantByte">RadiantByte</a>
 */

public class HttpClient {
    private static final int MAX_HTTP_THREADS = 2;
    private ConnectivityCallback m_callback;
    private ConnectivityManager m_connectivityManager;
    private final Context m_context;
    private final ExecutorService m_executor;
    private PowerInfoReceiver m_power_receiver;

    public native void createClientInstance();

    public native void deleteClientInstance();

    public native void dispatchCallback(String str, int i, Object[] objArr, byte[] bArr);

    protected boolean hasConnectivityManager() {
        return true;
    }

    public native void onCostChange(boolean z);

    public native void onPowerChange(boolean z, boolean z2);

    public native void setCacheFilePath(String str);

    public native void setDeviceInfo(String str, String str2, String str3);

    public native void setSystemInfo(String str, String str2, String str3, String str4, String str5, String str6);

    static class FutureShim extends FutureTask<Boolean> {
        FutureShim(Request request) {
            super(request, true);
        }

        @Override
        public boolean cancel(boolean z) {
            return super.cancel(z);
        }
    }

    public HttpClient(Context context) throws PackageManager.NameNotFoundException {
        this.m_context = context;
        File cacheDir = null;
        try {
            cacheDir = context.getCacheDir();
        } catch (Exception ignored) {
        }
        if (cacheDir == null) {
            String tmp = System.getProperty("java.io.tmpdir");
            if (tmp != null && !tmp.isEmpty()) {
                cacheDir = new File(tmp);
            }
        }
        String cacheFilePath = "";
        if (cacheDir != null) {
            try {
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs();
                }
                cacheFilePath = new File(cacheDir, "maesdk_cache.db").getAbsolutePath();
            } catch (Exception ignored) {
            }
        }
        android.util.Log.i("BclOneDS", "EventsSDK cache file=" + cacheFilePath);
        setCacheFilePath(cacheFilePath);
        setDeviceInfo(
                calculateID(context),
                Build.MANUFACTURER != null ? Build.MANUFACTURER : "",
                Build.MODEL != null ? Build.MODEL : ""
        );
        calculateAndSetSystemInfo(context);
        this.m_executor = createExecutor();
        createClientInstance();
        if (hasConnectivityManager() && context.checkSelfPermission("android.permission.ACCESS_NETWORK_STATE") == 0) {
            try {
                ConnectivityManager connectivityManager = (ConnectivityManager) context.getSystemService("connectivity");
                this.m_connectivityManager = connectivityManager;
                if (connectivityManager != null) {
                    boolean zIsActiveNetworkMetered = connectivityManager.isActiveNetworkMetered();
                    this.m_callback = new ConnectivityCallback(this, zIsActiveNetworkMetered);
                    onCostChange(zIsActiveNetworkMetered);
                    this.m_connectivityManager.registerDefaultNetworkCallback(this.m_callback);
                }
            } catch (Exception unused) {
            }
        }
        this.m_power_receiver = new PowerInfoReceiver(this);
        try {
            Intent intentRegisterReceiver = context.registerReceiver(this.m_power_receiver, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
            if (intentRegisterReceiver != null) {
                this.m_power_receiver.onReceive(context, intentRegisterReceiver);
            }
        } catch (Exception ignored) {
            this.m_power_receiver = null;
        }
    }

    private static String getLanguageTag(Locale locale) {
        if (locale == null) {
            return "en-US";
        }
        String tag = locale.toLanguageTag();
        return tag != null ? tag : "en-US";
    }

    private static String getTimeZone() {
        try {
            String str = new SimpleDateFormat("Z", Locale.US).format(Calendar.getInstance(TimeZone.getTimeZone("GMT"), Locale.US).getTime());
            if (str == null || str.length() < 3) {
                return "+00:00";
            }
            int length = str.length() - 2;
            return str.substring(0, length) + ':' + str.substring(length);
        } catch (Exception ignored) {
            return "+00:00";
        }
    }

    private void calculateAndSetSystemInfo(Context context) throws PackageManager.NameNotFoundException {
        PackageInfo packageInfo;
        String packageName = context.getPackageName() != null ? context.getPackageName() : "";
        try {
            packageInfo = context.getPackageManager().getPackageInfo(packageName, 0);
        } catch (PackageManager.NameNotFoundException unused) {
            packageInfo = null;
        }
        String appVersion = (packageInfo != null && packageInfo.versionName != null) ? packageInfo.versionName : "";
        Locale locale = Locale.getDefault();
        try {
            if (context.getResources() != null && context.getResources().getConfiguration() != null) {
                if (Build.VERSION.SDK_INT >= 24 && !context.getResources().getConfiguration().getLocales().isEmpty()) {
                    locale = context.getResources().getConfiguration().getLocales().get(0);
                } else if (context.getResources().getConfiguration().locale != null) {
                    locale = context.getResources().getConfiguration().locale;
                }
            }
        } catch (Exception ignored) {
        }
        String languageTag = getLanguageTag(locale);
        String timeZone = getTimeZone();
        String osRelease = Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "GECOS III";
        String osIncremental = Build.VERSION.INCREMENTAL != null ? Build.VERSION.INCREMENTAL : "";
        String osFull = osRelease + " " + osIncremental;
        // Bedrock 1.26.50+ / 1.26.70+ libmaesdk.so crashes inside
        // Java_com_microsoft_applications_events_HttpClient_setSystemInfo ->
        // AndroidSystemInformationConnector::setValue -> GetStringUTFChars(NULL)
        // when invoked with the legacy 6-arg signature (likely expecting an extra arg in newer OneDS builds).
        // Skip the optional telemetry setter to keep XAL/game startup alive while keeping the native declaration intact.
        android.util.Log.i("BclOneDS", "Skipping native HttpClient.setSystemInfo to avoid libmaesdk NULL jstring abort (app=A:" + packageName + ", ver=" + appVersion + ", lang=" + languageTag + ", os=" + osFull + ", tz=" + timeZone + ")");
    }

    private String calculateID(Context context) {
        String string;
        try {
            string = Settings.Secure.getString(context.getContentResolver(), "android_id");
        } catch (Exception e) {
            string = e.toString();
        }
        if (string == null) {
            return "";
        }
        return "a:" + string;
    }

    protected ExecutorService createExecutor() {
        return Executors.newFixedThreadPool(2);
    }

    public void finalize() {
        ConnectivityCallback connectivityCallback = this.m_callback;
        if (connectivityCallback != null && this.m_connectivityManager != null) {
            try {
                this.m_connectivityManager.unregisterNetworkCallback(connectivityCallback);
            } catch (Exception ignored) {
            }
            this.m_callback = null;
        }
        if (this.m_power_receiver != null) {
            try {
                this.m_context.unregisterReceiver(this.m_power_receiver);
            } catch (Exception ignored) {
            }
            this.m_power_receiver = null;
        }
        deleteClientInstance();
        this.m_executor.shutdown();
    }

    public URL newUrl(String str) throws MalformedURLException {
        return new URL(str);
    }

    public FutureTask<Boolean> createTask(String str, String str2, byte[] bArr, String str3, int[] iArr, byte[] bArr2) {
        try {
            return new FutureShim(new Request(this, str, str2, bArr, str3, iArr, bArr2));
        } catch (Exception unused) {
            return null;
        }
    }

    public void executeTask(FutureTask<Boolean> futureTask) {
        this.m_executor.execute(futureTask);
    }
}
