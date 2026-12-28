package com.example.feature.drop.room;

import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Lightweight zero-dependency Java HTTP client for native A-Kit peers connecting
 * to a host device's temporary offline {@link GroupRoomServer}.
 */
public final class GroupRoomClient {

    private static final int CONNECT_TIMEOUT_MS = 3_500;
    private static final int READ_TIMEOUT_MS = 6_000;
    private static final int BUFFER_SIZE = 65_536;

    public interface TransferCallback {
        void onProgress(long bytesTransferred, long totalBytes, double speedBytesPerSec);
    }

    private GroupRoomClient() {
    }

    public static String joinRoom(String baseUrl, String roomCode, String peerId, String peerName) throws IOException {
        String urlStr = trimSlash(baseUrl) + "/api/room/join";
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("X-Room-Code", roomCode == null ? "" : roomCode.trim());
            conn.setRequestProperty("X-Peer-Id", peerId == null ? "" : peerId);
            conn.setRequestProperty("X-Peer-Name", urlEncode(peerName == null ? "A-Kit Peer" : peerName));
            conn.setDoOutput(false);
            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? conn.getInputStream() : conn.getErrorStream();
            String body = readUtf8(stream);
            if (code >= 400) {
                throw new IOException("Join rejected (" + code + "): " + body);
            }
            return body;
        } finally {
            conn.disconnect();
        }
    }

    public static String fetchRoomInfo(String baseUrl, String peerId, String peerName) throws IOException {
        String urlStr = trimSlash(baseUrl) + "/api/room/info";
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setUseCaches(false);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            if (peerId != null && !peerId.isEmpty()) {
                conn.setRequestProperty("X-Peer-Id", peerId);
            }
            if (peerName != null && !peerName.isEmpty()) {
                conn.setRequestProperty("X-Peer-Name", urlEncode(peerName));
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("Room unreachable (" + code + ")");
            }
            return readUtf8(conn.getInputStream());
        } finally {
            conn.disconnect();
        }
    }

    public static boolean sendSnippet(String baseUrl, String text, String peerName) throws IOException {
        String urlStr = trimSlash(baseUrl) + "/api/room/snippets";
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(payload.length);
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            conn.setRequestProperty("X-Peer-Name", urlEncode(peerName == null ? "A-Kit Peer" : peerName));
            try (OutputStream out = conn.getOutputStream()) {
                out.write(payload);
                out.flush();
            }
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } finally {
            conn.disconnect();
        }
    }

    public static boolean uploadFileStream(
        String baseUrl,
        String fileName,
        String mimeType,
        long contentLength,
        String peerId,
        String peerName,
        InputStream source,
        TransferCallback callback
    ) throws IOException {
        String urlStr = trimSlash(baseUrl) + "/api/room/upload";
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(0);
            conn.setDoOutput(true);
            conn.setRequestProperty("X-File-Name", urlEncode(fileName));
            conn.setRequestProperty("X-Mime-Type", mimeType == null ? "application/octet-stream" : mimeType);
            conn.setRequestProperty("X-Peer-Id", peerId == null ? "" : peerId);
            conn.setRequestProperty("X-Peer-Name", urlEncode(peerName == null ? "A-Kit Peer" : peerName));
            conn.setRequestProperty("Content-Type", mimeType == null ? "application/octet-stream" : mimeType);
            if (contentLength > 0L) {
                conn.setFixedLengthStreamingMode(contentLength);
            } else {
                conn.setChunkedStreamingMode(BUFFER_SIZE);
            }

            byte[] buf = new byte[BUFFER_SIZE];
            long total = 0L;
            long startMs = SystemClock.elapsedRealtime();
            long lastEmit = startMs;
            try (OutputStream out = new BufferedOutputStream(conn.getOutputStream(), BUFFER_SIZE)) {
                int n;
                while ((n = source.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    total += n;
                    if (callback != null) {
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastEmit >= 140L) {
                            double sec = Math.max(1L, now - startMs) / 1000.0;
                            callback.onProgress(total, contentLength, total / sec);
                            lastEmit = now;
                        }
                    }
                }
                out.flush();
            }
            int code = conn.getResponseCode();
            if (callback != null) {
                double sec = Math.max(1L, SystemClock.elapsedRealtime() - startMs) / 1000.0;
                callback.onProgress(total, Math.max(contentLength, total), total / sec);
            }
            return code >= 200 && code < 300;
        } finally {
            conn.disconnect();
        }
    }

    public static long downloadFileStream(
        String baseUrl,
        String fileId,
        OutputStream destination,
        TransferCallback callback
    ) throws IOException {
        String urlStr = trimSlash(baseUrl) + "/api/room/files/" + urlEncode(fileId);
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(0);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("Download failed (" + code + ")");
            }
            long totalExpected = conn.getContentLengthLong();
            byte[] buf = new byte[BUFFER_SIZE];
            long total = 0L;
            long startMs = SystemClock.elapsedRealtime();
            long lastEmit = startMs;
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), BUFFER_SIZE)) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    destination.write(buf, 0, n);
                    total += n;
                    if (callback != null) {
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastEmit >= 140L) {
                            double sec = Math.max(1L, now - startMs) / 1000.0;
                            callback.onProgress(total, totalExpected, total / sec);
                            lastEmit = now;
                        }
                    }
                }
                destination.flush();
            }
            if (callback != null) {
                double sec = Math.max(1L, SystemClock.elapsedRealtime() - startMs) / 1000.0;
                callback.onProgress(total, totalExpected > 0 ? totalExpected : total, total / sec);
            }
            return total;
        } finally {
            conn.disconnect();
        }
    }

    private static String trimSlash(String url) {
        if (url == null) return "";
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String urlEncode(String raw) {
        try {
            return URLEncoder.encode(raw, "UTF-8");
        } catch (Exception ignored) {
            return raw;
        }
    }

    private static String readUtf8(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = new BufferedInputStream(stream);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
