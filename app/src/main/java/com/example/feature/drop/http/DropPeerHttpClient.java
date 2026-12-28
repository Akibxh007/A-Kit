package com.example.feature.drop.http;

import android.net.Network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Low-level offline LAN HTTP client helper for Universal Drop and peer discovery.
 * Routes explicitly through a bound Wi-Fi {@link Network} when present with {@link Proxy#NO_PROXY}
 * so local transfers never stall on cellular fallback routes.
 */
public final class DropPeerHttpClient {

    public static final int STREAM_BUFFER_SIZE = 65_536;
    public static final int PING_TIMEOUT_MS = 2_500;
    public static final int TRANSFER_CONNECT_TIMEOUT_MS = 15_000;
    public static final int STATE_READ_TIMEOUT_MS = 12_000;

    private DropPeerHttpClient() {
    }

    public static HttpURLConnection openDirectConnection(URL url, Network boundNetwork) throws IOException {
        HttpURLConnection conn = boundNetwork != null
                ? (HttpURLConnection) boundNetwork.openConnection(url, Proxy.NO_PROXY)
                : (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        conn.setRequestProperty("Connection", "close");
        conn.setUseCaches(false);
        return conn;
    }

    public static String getUtf8(String urlString, Network boundNetwork, int connectTimeoutMs, int readTimeoutMs)
            throws IOException {
        HttpURLConnection conn = openDirectConnection(new URL(urlString), boundNetwork);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            return readStreamUtf8(conn.getInputStream());
        } finally {
            conn.disconnect();
        }
    }

    public static int postUtf8(
            String urlString,
            String body,
            String contentType,
            Network boundNetwork,
            int connectTimeoutMs,
            int readTimeoutMs
    ) throws IOException {
        byte[] payload = (body != null ? body : "").getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = openDirectConnection(new URL(urlString), boundNetwork);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        conn.setDoOutput(true);
        conn.setFixedLengthStreamingMode(payload.length);
        conn.setRequestProperty("Content-Type", contentType);
        try {
            try (OutputStream out = conn.getOutputStream()) {
                out.write(payload);
                out.flush();
            }
            return conn.getResponseCode();
        } finally {
            conn.disconnect();
        }
    }

    public static String trimTrailingSlash(String baseUrl) {
        if (baseUrl == null) {
            return "";
        }
        int end = baseUrl.length();
        while (end > 0 && baseUrl.charAt(end - 1) == '/') {
            end--;
        }
        return baseUrl.substring(0, end);
    }

    private static String readStreamUtf8(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(512);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            char[] buf = new char[2048];
            int n;
            while ((n = reader.read(buf)) >= 0) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }
}
