package com.microsoft.playfab.utilities.multiplayer;

import android.os.SystemClock;
import com.microsoft.xal.logging.XalAuthDiagnostics;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * @author <a href="https://github.com/RadiantByte">RadiantByte</a>
 */

final class HttpRequestMultiplayer {
    private static final Dispatcher DISPATCHER = new Dispatcher();
    static {
        DISPATCHER.setMaxRequests(64);
        DISPATCHER.setMaxRequestsPerHost(16);
    }
    private static final OkHttpClient client = new OkHttpClient.Builder()
            .dispatcher(DISPATCHER)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build();
    private byte[] context;
    private Request.Builder requestBuilder = new Request.Builder();

    public native void onRequestComplete(HttpResponseMultiplayer httpResponseMultiplayer, int i, byte[] bArr, byte[] bArr2);

    public native void onRequestFailure(byte[] bArr);

    public native void printErrorMessage(byte[] bArr);

    public static HttpRequestMultiplayer createHttpRequest() {
        return new HttpRequestMultiplayer();
    }

    public void setHttpUrl(String str) {
        if (str != null) {
            this.requestBuilder.url(str);
        }
    }

    public void setHttpMethodAndBody(String str, String str2, byte[] bArr) {
        if (bArr == null) {
            this.requestBuilder.method(str, null);
        } else {
            MediaType mediaType = str2 != null ? MediaType.parse(str2) : null;
            this.requestBuilder.method(str, RequestBody.create(bArr, mediaType));
        }
    }

    public void setHttpHeader(String str, String str2) {
        if (str != null && !str.isEmpty() && str2 != null) {
            this.requestBuilder.addHeader(str, str2);
        }
    }

    public void setContext(byte[] bArr) {
        this.context = bArr;
    }

    public void doAsyncRequest() {
        try {
            final Request request = this.requestBuilder.build();
            final String urlStr = request.url().toString();
            final String host = XalAuthDiagnostics.safeHost(urlStr);
            final String path = request.method() + ":" + XalAuthDiagnostics.safePath(urlStr);
            final long startMs = SystemClock.elapsedRealtime();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException iOException) {
                    long elapsed = SystemClock.elapsedRealtime() - startMs;
                    String err = call.isCanceled() ? "CANCELED" : iOException.getClass().getSimpleName();
                    XalAuthDiagnostics.recordHttp(XalAuthDiagnostics.getAppContext(), "PF_MP", host, path, 0, -1L, err, elapsed);
                    try {
                        HttpRequestMultiplayer.this.onRequestFailure(HttpRequestMultiplayer.this.context);
                    } catch (Throwable t) {
                        XalAuthDiagnostics.recordHttp(XalAuthDiagnostics.getAppContext(), "PF_MP_JNI_ERR", host, path, 0, -1L, t.getClass().getSimpleName(), elapsed);
                    }
                }

                @Override
                public void onResponse(Call call, Response response) {
                    long elapsed = SystemClock.elapsedRealtime() - startMs;
                    try (Response resp = response) {
                        ResponseBody body = resp.body();
                        byte[] bytes = body != null ? body.bytes() : new byte[0];
                        XalAuthDiagnostics.recordHttp(XalAuthDiagnostics.getAppContext(), "PF_MP", host, path, resp.code(), bytes.length, resp.code() >= 400 ? "HTTP_" + resp.code() : null, elapsed);
                        HttpRequestMultiplayer.this.onRequestComplete(new HttpResponseMultiplayer(resp), resp.code(), bytes, HttpRequestMultiplayer.this.context);
                    } catch (Throwable t) {
                        XalAuthDiagnostics.recordHttp(XalAuthDiagnostics.getAppContext(), "PF_MP_ERR", host, path, response.code(), -1L, t.getClass().getSimpleName(), elapsed);
                        try {
                            HttpRequestMultiplayer.this.onRequestFailure(HttpRequestMultiplayer.this.context);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        } catch (Exception e) {
            try {
                onRequestFailure(this.context);
                StringWriter stringWriter = new StringWriter();
                e.printStackTrace(new PrintWriter(stringWriter));
                printErrorMessage(stringWriter.toString().getBytes());
            } catch (Throwable ignored) {
            }
        }
    }
}
