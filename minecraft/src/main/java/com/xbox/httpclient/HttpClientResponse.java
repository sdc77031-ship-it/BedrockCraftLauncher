package com.xbox.httpclient;

import android.content.Context;
import com.microsoft.xal.logging.XalAuthDiagnostics;
import okhttp3.Response;
import okio.Okio;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.OutputStream;


public class HttpClientResponse {
    private final long callHandle;
    private final Response response;
    private final Context diagContext;
    private final String diagHost;
    private final String diagStage;
    private final String diagPath;

    public HttpClientResponse(long j, Response response) {
        this(j, response, null, null, null, null);
    }

    HttpClientResponse(long j, Response response, Context diagContext, String diagHost) {
        this(j, response, diagContext, diagHost, null, null);
    }

    HttpClientResponse(long j, Response response, Context diagContext, String diagHost, String diagStage, String diagPath) {
        callHandle = j;
        this.response = response;
        this.diagContext = diagContext;
        this.diagHost = diagHost;
        this.diagStage = diagStage;
        this.diagPath = diagPath;
    }

    public int getNumHeaders() {
        return this.response.headers().size();
    }

    public String getHeaderNameAtIndex(int i) {
        if (i < 0 || i >= response.headers().size()) {
            return null;
        }
        return response.headers().name(i);
    }

    public String getHeaderValueAtIndex(int i) {
        if (i < 0 || i >= response.headers().size()) {
            return null;
        }
        return response.headers().value(i);
    }

    public void getResponseBodyBytes() throws IOException {
        NativeOutputStream out = new NativeOutputStream(callHandle);
        try {
            if (response.body() != null) {
                response.body().source().readAll(Okio.sink(out));
            }
            if (diagContext != null && diagHost != null && diagStage != null) {
                boolean logBody = "PlayFab Auth".equals(diagStage)
                        || diagHost.contains("authorization.")
                        || (response.code() == 200 && out.totalBytes == 0L);
                if (logBody) {
                    XalAuthDiagnostics.recordHttp(
                            diagContext,
                            out.totalBytes == 0L ? "HTTP_EMPTY" : "HTTP_BODY",
                            diagHost,
                            diagPath,
                            response.code(),
                            out.totalBytes,
                            null,
                            0L
                    );
                }
            }
        } catch (IOException io) {
            if (diagContext != null && diagHost != null) {
                XalAuthDiagnostics.recordHttp(diagContext, "HTTP_BODY_ERR", diagHost, diagPath, response.code(), out.totalBytes, io.getClass().getSimpleName(), 0L);
            }
            throw io;
        } catch (Throwable t) {
            if (diagContext != null && diagHost != null) {
                XalAuthDiagnostics.recordHttp(diagContext, "HTTP_BODY_ERR", diagHost, diagPath, response.code(), out.totalBytes, t.getClass().getSimpleName(), 0L);
            }
            throw new IOException("Response body read failed: " + t.getClass().getSimpleName(), t);
        } finally {
            response.close();
        }
    }

    public int getResponseCode() {
        return response.code();
    }

    private final class NativeOutputStream extends OutputStream {
        private final long callHandle;
        long totalBytes = 0L;

        public NativeOutputStream(long callHandle) {
            this.callHandle = callHandle;
        }

        private native void nativeWrite(long callHandle, byte[] b, int off, int len) throws IOException;

        @Override
        public void write(byte[] bArr) throws IOException {
            write(bArr, 0, bArr.length);
        }

        @Override
        public void write(@NotNull byte[] b, int off, int len) throws IOException {
            b.getClass();
            if (off < 0 || len < 0 || off + len > b.length) {
                throw new IndexOutOfBoundsException();
            }
            nativeWrite(callHandle, b, off, len);
            totalBytes += len;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b});
        }
    }
}
