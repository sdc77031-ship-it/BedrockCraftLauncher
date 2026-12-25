package com.xbox.httpclient;

import android.content.Context;
import android.os.SystemClock;
import com.microsoft.xal.logging.XalAuthDiagnostics;
import okhttp3.*;
import okio.ByteString;
import org.jetbrains.annotations.NotNull;

import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;


public final class HttpClientWebSocket extends WebSocketListener {
    private static final OkHttpClient OK_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .build();
    private static volatile Context sDiagContext;

    private final long owner;
    private final Headers.Builder headers = new Headers.Builder();
    private volatile WebSocket socket;
    private long pingInterval = 0;
    private volatile String diagHost = "unknown";
    private volatile long connectStartMs = 0L;

    HttpClientWebSocket(long j) {
        this.owner = j;
    }

    static void setDiagContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            sDiagContext = app != null ? app : context;
        }
    }

    public native void onBinaryMessage(ByteBuffer byteBuffer);

    public native void onClose(int i);

    @Override
    public void onClosing(@NotNull WebSocket webSocket, int code, @NotNull String reason) {
        try {
            webSocket.close(code, reason);
        } catch (Throwable ignored) {
        }
    }

    public native void onFailure(int responseCode);

    public native void onMessage(String text);

    public native void onOpen();

    public void setPingInterval(long j) {
        this.pingInterval = Math.max(0L, j);
    }

    public void addHeader(String str, String str2) {
        if (str != null && !str.isEmpty() && str2 != null) {
            this.headers.add(str, str2);
        }
    }

    public void connect(String url, String header) {
        if (header != null && !header.isEmpty()) {
            addHeader("Sec-WebSocket-Protocol", header);
        }
        this.diagHost = XalAuthDiagnostics.safeHost(url);
        this.connectStartMs = SystemClock.elapsedRealtime();
        XalAuthDiagnostics.recordHost(sDiagContext, "WS_CONNECT", diagHost, 0, null, 0L);
        try {
            Request request = new Request.Builder()
                    .url(url)
                    .headers(headers.build())
                    .build();
            OkHttpClient client = pingInterval > 0
                    ? OK_CLIENT.newBuilder().pingInterval(pingInterval, TimeUnit.SECONDS).build()
                    : OK_CLIENT;
            this.socket = client.newWebSocket(request, this);
        } catch (Throwable t) {
            long elapsed = SystemClock.elapsedRealtime() - connectStartMs;
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_FAIL", diagHost, 0, t.getClass().getSimpleName(), elapsed);
            try {
                onFailure(-1);
            } catch (Throwable jniErr) {
                XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, 0, jniErr.getClass().getSimpleName(), elapsed);
            }
        }
    }

    public boolean sendMessage(String str) {
        WebSocket ws = this.socket;
        return ws != null && str != null && ws.send(str);
    }

    public boolean sendBinaryMessage(ByteBuffer byteBuffer) {
        WebSocket ws = this.socket;
        return ws != null && byteBuffer != null && ws.send(ByteString.of(byteBuffer));
    }

    public void disconnect(int code) {
        WebSocket ws = this.socket;
        if (ws != null) {
            ws.close(code, null);
        }
    }

    @Override
    public void onOpen(@NotNull WebSocket webSocket, @NotNull Response response) {
        long elapsed = SystemClock.elapsedRealtime() - connectStartMs;
        XalAuthDiagnostics.recordHost(sDiagContext, "WS_OPEN", diagHost, response.code(), null, elapsed);
        try {
            onOpen();
        } catch (Throwable t) {
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, response.code(), t.getClass().getSimpleName(), elapsed);
        }
    }

    @Override
    public void onFailure(@NotNull WebSocket webSocket, @NotNull Throwable th, Response response) {
        long elapsed = SystemClock.elapsedRealtime() - connectStartMs;
        int code = response != null ? response.code() : -1;
        XalAuthDiagnostics.recordHost(sDiagContext, "WS_FAIL", diagHost, code > 0 ? code : 0, th.getClass().getSimpleName(), elapsed);
        try {
            onFailure(code);
        } catch (Throwable t) {
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, code > 0 ? code : 0, t.getClass().getSimpleName(), elapsed);
        }
    }

    @Override
    public void onClosed(@NotNull WebSocket webSocket, int i, @NotNull String str) {
        long elapsed = SystemClock.elapsedRealtime() - connectStartMs;
        XalAuthDiagnostics.recordHost(sDiagContext, "WS_CLOSE", diagHost, i, null, elapsed);
        try {
            onClose(i);
        } catch (Throwable t) {
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, i, t.getClass().getSimpleName(), elapsed);
        }
    }

    @Override
    public void onMessage(@NotNull WebSocket webSocket, @NotNull String text) {
        try {
            onMessage(text);
        } catch (Throwable t) {
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, 0, t.getClass().getSimpleName(), 0L);
        }
    }

    @Override
    public void onMessage(@NotNull WebSocket webSocket, @NotNull ByteString byteString) {
        try {
            ByteBuffer byteBufferAllocateDirect = ByteBuffer.allocateDirect(byteString.size());
            byteBufferAllocateDirect.put(byteString.toByteArray());
            byteBufferAllocateDirect.position(0);
            onBinaryMessage(byteBufferAllocateDirect);
        } catch (Throwable t) {
            XalAuthDiagnostics.recordHost(sDiagContext, "WS_JNI_ERR", diagHost, 0, t.getClass().getSimpleName(), 0L);
        }
    }

    @Override
    protected void finalize() {
        WebSocket ws = this.socket;
        if (ws != null) {
            try {
                ws.cancel();
            } catch (Throwable ignored) {
            }
        }
    }
}
