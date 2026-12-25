package com.microsoft.xal.logging;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Redacted diagnostic journal for Microsoft OAuth / Xbox Live / XSTS / Minecraft auth flow.
 *
 * Security invariants:
 * - NEVER logs passwords, Authorization Codes, access/refresh/XSTS tokens, cookies, or URL query strings.
 * - Records only stage label, host, HTTP status code, error type, and elapsed duration in ms.
 * - Persisted inside app-private `filesDir/xal_auth_log.txt` (shared across `:minecraft` and main UI).
 */
public final class XalAuthDiagnostics {
    private static final String TAG = "BclXalAuth";
    private static final String LOG_FILE = "xal_auth_log.txt";
    private static final int MAX_LINES = 250;
    private static volatile Context sAppContext;
    private static final Object LOCK = new Object();
    private static final java.util.concurrent.ExecutorService WRITE_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "bcl-xal-diag");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });

    private XalAuthDiagnostics() {}

    public static Context getAppContext() {
        return sAppContext;
    }

    public static String classifyStage(String rawUrl) {
        String host = safeHost(rawUrl).toLowerCase(Locale.US);
        if (host.contains("login.live.com") || host.contains("login.microsoftonline.com")
                || host.contains("account.live.com") || host.contains("login.windows.net")
                || host.contains("login.microsoft.com")) {
            return "Microsoft OAuth";
        }
        if (host.contains("user.auth.xboxlive.com") || host.contains("device.auth.xboxlive.com")
                || host.contains("title.auth.xboxlive.com") || host.contains("sisu.xboxlive.com")) {
            return "Xbox Live Auth";
        }
        if (host.contains("xsts.auth.xboxlive.com")) {
            return "XSTS Token";
        }
        if (host.contains("profile.xboxlive.com")) {
            return "Xbox Profile";
        }
        if (host.contains("minecraft-services.net") || host.contains("minecraftservices.com")) {
            return "Minecraft Services";
        }
        if (host.contains("playfabapi.com") || host.contains("playfab.com")) {
            return "PlayFab Auth";
        }
        if (host.contains("xboxlive.com") || host.contains("xbox.com") || host.contains("minecraft.net")) {
            return "Xbox/MC API";
        }
        if (rawUrl != null && rawUrl.startsWith("ms-xal-")) {
            return "Redirect URI";
        }
        return null;
    }

    public static String safeHost(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return "unknown";
        try {
            URI uri = URI.create(rawUrl);
            String host = uri.getHost();
            if (host != null && !host.isEmpty()) return host;
            String scheme = uri.getScheme();
            return scheme != null ? scheme + "://" : "unknown";
        } catch (Throwable ignored) {
            int q = rawUrl.indexOf('?');
            String base = q >= 0 ? rawUrl.substring(0, q) : rawUrl;
            return base.length() > 48 ? base.substring(0, 48) : base;
        }
    }

    /**
     * Returns a sanitized URL path with query/fragment stripped and UUIDs/long IDs redacted.
     * Safe for diagnostics (never exposes auth codes, tokens, cookies, or user IDs).
     */
    public static String safePath(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return "/";
        try {
            URI uri = URI.create(rawUrl);
            String path = uri.getRawPath();
            if (path == null || path.isEmpty()) return "/";
            path = path.replaceAll("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "{id}");
            path = path.replaceAll("/[0-9]{6,}", "/{id}");
            path = path.replaceAll("(?i)/[0-9a-f]{20,}", "/{id}");
            return path.length() > 60 ? path.substring(0, 60) : path;
        } catch (Throwable ignored) {
            return "/";
        }
    }

    public static void record(Context context, String stage, int httpCode, String errorType, long elapsedMs) {
        recordHost(context, stage, null, httpCode, errorType, elapsedMs);
    }

    public static void recordHost(Context context, String stage, String host, int httpCode, String errorType, long elapsedMs) {
        recordHttp(context, stage, host, null, httpCode, -1L, errorType, elapsedMs);
    }

    public static void recordHttp(Context context, String stage, String host, String path, int httpCode, long bytes, String errorType, long elapsedMs) {
        if (context != null && sAppContext == null) {
            try {
                Context appCtx = context.getApplicationContext();
                sAppContext = appCtx != null ? appCtx : context;
            } catch (Throwable ignored) {
            }
        }
        String safeStage = stage != null ? stage : "Auth";
        String safeHost = (host != null && !host.isEmpty()) ? " host=" + sanitizeHost(host) : "";
        String safePath = (path != null && !path.isEmpty()) ? " path=" + sanitizeText(path) : "";
        String bytesStr = bytes >= 0 ? " bytes=" + bytes : "";
        String safeErr = (errorType == null || errorType.isEmpty()) ? "ok" : sanitizeText(errorType);
        String codeStr = httpCode > 0 ? String.valueOf(httpCode) : "-";
        String ts = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
        String line = String.format(Locale.US, "[%s] stage=%s%s%s http=%s%s err=%s dt=%dms", ts, safeStage, safeHost, safePath, codeStr, bytesStr, safeErr, Math.max(0L, elapsedMs));

        if (!"ok".equals(safeErr) || httpCode >= 400) {
            Log.w(TAG, line);
        } else {
            Log.i(TAG, line);
        }

        Context effectiveCtx = context != null ? context : sAppContext;
        if (effectiveCtx == null) return;
        File appFiles = null;
        try {
            Context appCtx = effectiveCtx.getApplicationContext();
            appFiles = (appCtx != null ? appCtx : effectiveCtx).getFilesDir();
        } catch (Throwable t) {
            Log.w(TAG, "filesDir unavailable: " + t.getClass().getSimpleName());
        }
        if (appFiles == null) return;

        final File targetDir = appFiles;
        WRITE_EXECUTOR.execute(() -> writeLine(targetDir, line));
    }

    private static void writeLine(File appFiles, String line) {
        synchronized (LOCK) {
            File file = new File(appFiles, LOG_FILE);
            try {
                try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "rw");
                     java.nio.channels.FileChannel channel = raf.getChannel();
                     java.nio.channels.FileLock ignoredLock = channel.lock()) {
                    long len = raf.length();
                    String content = "";
                    if (len > 0 && len < 262144) {
                        byte[] buf = new byte[(int) len];
                        raf.seek(0);
                        raf.readFully(buf);
                        content = new String(buf, StandardCharsets.UTF_8);
                    }
                    List<String> lines = new ArrayList<>();
                    for (String existing : content.split("\n")) {
                        if (!existing.trim().isEmpty()) lines.add(existing);
                    }
                    lines.add(line);
                    if (lines.size() > MAX_LINES) {
                        lines = lines.subList(lines.size() - MAX_LINES, lines.size());
                    }
                    StringBuilder out = new StringBuilder();
                    for (String l : lines) {
                        out.append(l).append('\n');
                    }
                    byte[] outBytes = out.toString().getBytes(StandardCharsets.UTF_8);
                    raf.seek(0);
                    raf.setLength(0);
                    raf.write(outBytes);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Locked write failed (" + t.getClass().getSimpleName() + "), using append fallback");
                try (FileOutputStream fos = new FileOutputStream(file, true)) {
                    fos.write((line + '\n').getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                } catch (Throwable t2) {
                    Log.w(TAG, "Fallback write failed: " + t2.getClass().getSimpleName());
                }
            }
        }
    }

    public static String readAll(Context context) {
        if (context == null) return "";
        synchronized (LOCK) {
            try {
                Context appCtx = context.getApplicationContext();
                File file = new File((appCtx != null ? appCtx : context).getFilesDir(), LOG_FILE);
                if (!file.isFile()) return "";
                try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
                    long len = Math.min(raf.length(), 262144L);
                    if (len <= 0) return "";
                    byte[] buf = new byte[(int) len];
                    raf.readFully(buf);
                    return new String(buf, StandardCharsets.UTF_8).trim();
                }
            } catch (Throwable t) {
                Log.w(TAG, "readAll failed: " + t.getClass().getSimpleName());
                return "";
            }
        }
    }

    public static void clear(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            try {
                Context appCtx = context.getApplicationContext();
                File file = new File((appCtx != null ? appCtx : context).getFilesDir(), LOG_FILE);
                if (file.exists()) file.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String sanitizeHost(String raw) {
        String h = raw.replace('\n', ' ').replace('\r', ' ').replace(' ', '_');
        int q = h.indexOf('?');
        if (q >= 0) h = h.substring(0, q);
        int p = h.indexOf('/');
        if (p >= 0 && !h.endsWith("://")) h = h.substring(0, p);
        return h.length() > 64 ? h.substring(0, 64) : h;
    }

    private static String sanitizeText(String raw) {
        // Strip anything resembling query params, tokens, codes, or long secrets
        String stripped = raw.replace('\n', ' ').replace('\r', ' ');
        int q = stripped.indexOf('?');
        if (q >= 0) stripped = stripped.substring(0, q);
        int h = stripped.indexOf('#');
        if (h >= 0) stripped = stripped.substring(0, h);
        stripped = stripped.replaceAll("(?i)(code|token|access_token|refresh_token|password|cookie)=[^&\\s]+", "$1=[REDACTED]");
        return stripped.length() > 80 ? stripped.substring(0, 80) : stripped;
    }
}
