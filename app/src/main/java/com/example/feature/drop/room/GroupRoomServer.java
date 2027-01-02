package com.example.feature.drop.room;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.example.feature.drop.DropWebPortalHtml;
import com.example.feature.drop.http.HttpHeaderUtils;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight, zero-dependency Java HTTP/1.1 + SSE Group Room Server.
 *
 * Serves the offline-ready A-Kit web dashboard ({@code assets/web/*}) and coordinates
 * temporary 1-to-many file broadcasting across native A-Kit peers and web browsers.
 * Closing the room immediately closes all sockets, stops all executors, and wipes metadata.
 */
public final class GroupRoomServer {

    public static final int DEFAULT_PORT = 8088;
    private static final int HEADER_TIMEOUT_MS = 15_000;
    private static final int UPLOAD_IDLE_TIMEOUT_MS = 30_000;
    private static final long MAX_UPLOAD_BYTES = 16L * 1024L * 1024L * 1024L;

    public interface Callback {
        void onServerStarted(int port, String roomCode, String hostIp);
        void onServerStopped();
        void onServerError(String message);
    }

    private final Context appContext;
    private final RoomSessionManager sessionManager;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile ServerSocket serverSocket;
    private volatile ParallelStreamDispatcher dispatcher;
    private volatile Thread acceptThread;
    private volatile int boundPort = DEFAULT_PORT;
    private volatile String hostIp;

    public GroupRoomServer(Context context, RoomSessionManager sessionManager) {
        this.appContext = context.getApplicationContext();
        this.sessionManager = sessionManager;
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getBoundPort() {
        return boundPort;
    }

    public String getHostIp() {
        return hostIp;
    }

    public synchronized void start(String hostDisplayName, String roomName, Callback callback) {
        if (running.get()) {
            return;
        }
        String code = sessionManager.openNewRoom(hostDisplayName, roomName);
        this.hostIp = NetworkUtils.detectLocalHostIpv4();
        this.dispatcher = new ParallelStreamDispatcher(24, 8);

        ServerSocket bound = bindAvailablePort();
        if (bound == null) {
            sessionManager.closeAndWipe();
            dispatcher.shutdownNow();
            if (callback != null) {
                callback.onServerError("Could not bind a local Wi-Fi port for Group Room.");
            }
            return;
        }
        this.serverSocket = bound;
        this.boundPort = bound.getLocalPort();
        this.running.set(true);

        if (callback != null) {
            callback.onServerStarted(this.boundPort, code, this.hostIp);
        }

        acceptThread = new Thread(() -> {
            try {
                while (running.get() && !bound.isClosed()) {
                    Socket client;
                    try {
                        client = bound.accept();
                    } catch (IOException ex) {
                        break;
                    }
                    ParallelStreamDispatcher activeDispatcher = this.dispatcher;
                    if (activeDispatcher == null || !activeDispatcher.submitConnection(() -> handleClient(client))) {
                        safeClose(client);
                    }
                }
            } finally {
                stopInternal(callback);
            }
        }, "akit-group-room-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public synchronized void stop() {
        stopInternal(null);
    }

    private void stopInternal(Callback callback) {
        boolean wasRunning = running.getAndSet(false);
        ServerSocket sock = this.serverSocket;
        this.serverSocket = null;
        if (sock != null) {
            try {
                sock.close();
            } catch (IOException ignored) {
            }
        }
        ParallelStreamDispatcher d = this.dispatcher;
        this.dispatcher = null;
        if (d != null) {
            d.shutdownNow();
        }
        sessionManager.closeAndWipe();
        if (wasRunning && callback != null) {
            callback.onServerStopped();
        }
    }

    private ServerSocket bindAvailablePort() {
        try {
            InetAddress wildcard = InetAddress.getByName("0.0.0.0");
            for (int port = DEFAULT_PORT; port <= DEFAULT_PORT + 12; port++) {
                try {
                    ServerSocket candidate = new ServerSocket();
                    candidate.setReuseAddress(true);
                    candidate.bind(new InetSocketAddress(wildcard, port), 48);
                    return candidate;
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private void handleClient(Socket socket) {
        try (Socket client = socket) {
            client.setSoTimeout(HEADER_TIMEOUT_MS);
            client.setTcpNoDelay(true);
            client.setReceiveBufferSize(ParallelStreamDispatcher.STREAM_BUFFER_BYTES);
            client.setSendBufferSize(ParallelStreamDispatcher.STREAM_BUFFER_BYTES);

            String remoteIp = client.getInetAddress() != null ? client.getInetAddress().getHostAddress() : "";
            BufferedInputStream in = new BufferedInputStream(client.getInputStream(), ParallelStreamDispatcher.STREAM_BUFFER_BYTES);
            BufferedOutputStream out = new BufferedOutputStream(client.getOutputStream(), ParallelStreamDispatcher.STREAM_BUFFER_BYTES);

            String requestLine = readAsciiLine(in);
            if (requestLine == null) {
                return;
            }
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                return;
            }
            String method = parts[0].toUpperCase(Locale.US);
            String fullTarget = parts[1];
            int qMark = fullTarget.indexOf('?');
            String path = qMark >= 0 ? fullTarget.substring(0, qMark) : fullTarget;
            String query = qMark >= 0 ? fullTarget.substring(qMark + 1) : "";

            Map<String, String> headers = new HashMap<>();
            String headerLine;
            while ((headerLine = readAsciiLine(in)) != null && !headerLine.isEmpty()) {
                int colon = headerLine.indexOf(':');
                if (colon > 0) {
                    headers.put(
                        headerLine.substring(0, colon).trim().toLowerCase(Locale.US),
                        headerLine.substring(colon + 1).trim()
                    );
                }
            }

            if ("100-continue".equalsIgnoreCase(headers.get("expect"))) {
                out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
            }

            long contentLength = parseLong(headers.get("content-length"), -1L);
            boolean isChunked = HttpHeaderUtils.isChunkedTransfer(headers);
            String ua = headers.getOrDefault("user-agent", "").toLowerCase(Locale.US);
            boolean likelyBrowser = ua.contains("mozilla") || ua.contains("chrome") || ua.contains("safari");

            if ("OPTIONS".equals(method)) {
                writeBytes(out, 204, "No Content", "text/plain", new byte[0]);
                return;
            }

            if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                sessionManager.touchMemberByIp(remoteIp, likelyBrowser);
                String html = DropWebPortalHtml.INSTANCE.renderIndex(appContext, sessionManager.getRoomName());
                writeBytes(out, 200, "OK", "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("GET".equals(method) && "/styles.css".equals(path)) {
                byte[] css = DropWebPortalHtml.INSTANCE.readAssetBytes(appContext, "styles.css");
                if (css != null) {
                    writeBytes(out, 200, "OK", "text/css; charset=utf-8", css);
                } else {
                    writeBytes(out, 404, "Not Found", "text/plain", new byte[0]);
                }
                return;
            }

            if ("GET".equals(method) && "/app.js".equals(path)) {
                byte[] js = DropWebPortalHtml.INSTANCE.readAssetBytes(appContext, "app.js");
                if (js != null) {
                    writeBytes(out, 200, "OK", "application/javascript; charset=utf-8", js);
                } else {
                    writeBytes(out, 404, "Not Found", "text/plain", new byte[0]);
                }
                return;
            }

            if ("GET".equals(method) && ("/api/ping".equals(path) || "/api/room/ping".equals(path))) {
                String json = "{\"status\":\"ok\",\"mode\":\"room\",\"device\":\""
                    + NetworkUtils.escapeJson(sessionManager.getHostName())
                    + "\",\"roomCode\":\""
                    + NetworkUtils.escapeJson(sessionManager.getRoomCode()) + "\"}";
                writeBytes(out, 200, "OK", "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("GET".equals(method) && ("/api/room/info".equals(path) || "/api/state".equals(path))) {
                sessionManager.touchMemberByIp(remoteIp, likelyBrowser);
                String baseUrl = NetworkUtils.buildBaseUrl(hostIp != null ? hostIp : NetworkUtils.detectLocalHostIpv4(), boundPort);
                String json = sessionManager.serializeRoomInfoJson(baseUrl);
                writeBytes(out, 200, "OK", "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("POST".equals(method) && "/api/room/join".equals(path)) {
                Map<String, String> params = parseQueryParams(query);
                String peerName = headers.getOrDefault("x-peer-name", params.getOrDefault("name", ""));
                String peerId = headers.getOrDefault("x-peer-id", params.getOrDefault("id", ""));
                String suppliedCode = headers.getOrDefault("x-room-code", params.getOrDefault("code", ""));
                if (!suppliedCode.isEmpty() && !sessionManager.getRoomCode().equalsIgnoreCase(suppliedCode.trim())) {
                    writeBytes(out, 403, "Forbidden", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"Invalid room code\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                RoomSessionManager.RoomMember m = sessionManager.registerOrTouchMember(
                    peerId, decodeUrl(peerName), remoteIp, likelyBrowser
                );
                String json = "{\"ok\":true,\"memberId\":\"" + NetworkUtils.escapeJson(m != null ? m.id : "")
                    + "\",\"roomName\":\"" + NetworkUtils.escapeJson(sessionManager.getRoomName())
                    + "\",\"allowMembersToSend\":" + sessionManager.isAllowMembersToSend() + "}";
                writeBytes(out, 200, "OK", "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("POST".equals(method) && "/api/room/heartbeat".equals(path)) {
                String peerId = headers.getOrDefault("x-peer-id", "");
                if (!peerId.isEmpty()) {
                    sessionManager.registerOrTouchMember(peerId, headers.getOrDefault("x-peer-name", ""), remoteIp, likelyBrowser);
                } else {
                    sessionManager.touchMemberByIp(remoteIp, likelyBrowser);
                }
                writeBytes(out, 200, "OK", "application/json; charset=utf-8",
                    ("{\"ok\":true,\"deviceCount\":" + sessionManager.snapshot().totalDeviceCount() + "}")
                        .getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("GET".equals(method) && "/api/room/events".equals(path)) {
                client.setSoTimeout(0);
                sessionManager.touchMemberByIp(remoteIp, likelyBrowser);
                handleSseStream(out);
                return;
            }

            if ("POST".equals(method) && ("/api/snippets".equals(path) || "/api/room/snippets".equals(path))) {
                byte[] body = HttpHeaderUtils.readRequestBody(in, contentLength, isChunked, 64 * 1024);
                String text = new String(body, StandardCharsets.UTF_8);
                String sender = decodeUrl(headers.getOrDefault("x-peer-name", remoteIp.isEmpty() ? "Member" : "Peer (" + remoteIp + ")"));
                sessionManager.addSnippet(text, sender);
                writeBytes(out, 200, "OK", "application/json; charset=utf-8",
                    "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
                return;
            }

            if ("POST".equals(method) && ("/api/upload".equals(path) || "/api/room/upload".equals(path))) {
                if (!sessionManager.isAllowMembersToSend()) {
                    writeBytes(out, 403, "Forbidden", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"Host disabled member uploads\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (contentLength <= 0L || contentLength > MAX_UPLOAD_BYTES) {
                    writeBytes(out, 413, "Payload Too Large", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"Invalid file size\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                client.setSoTimeout(UPLOAD_IDLE_TIMEOUT_MS);
                String rawName = decodeUrl(headers.getOrDefault("x-file-name", "RoomFile_" + System.currentTimeMillis()));
                String mimeType = headers.getOrDefault("x-mime-type", "application/octet-stream");
                String sender = decodeUrl(headers.getOrDefault("x-peer-name", remoteIp.isEmpty() ? "Member" : "Peer (" + remoteIp + ")"));
                String senderId = headers.getOrDefault("x-peer-id", remoteIp);

                RoomSessionManager.RoomFileOffer offer = saveIncomingUpload(in, rawName, mimeType, contentLength, sender, senderId);
                if (offer != null) {
                    String json = "{\"ok\":true,\"id\":\"" + NetworkUtils.escapeJson(offer.id) + "\"}";
                    writeBytes(out, 200, "OK", "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
                } else {
                    writeBytes(out, 500, "Internal Server Error", "application/json; charset=utf-8",
                        "{\"ok\":false}".getBytes(StandardCharsets.UTF_8));
                }
                return;
            }

            if ("GET".equals(method) && (path.startsWith("/api/files/") || path.startsWith("/api/room/files/"))) {
                String prefix = path.startsWith("/api/room/files/") ? "/api/room/files/" : "/api/files/";
                String fileId = decodeUrl(path.substring(prefix.length()));
                RoomSessionManager.RoomFileOffer offer = sessionManager.findFileOffer(fileId);
                if (offer == null) {
                    writeBytes(out, 404, "Not Found", "text/plain", "File not found".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                client.setSoTimeout(UPLOAD_IDLE_TIMEOUT_MS);
                streamOfferToClient(out, offer, remoteIp);
                return;
            }

            writeBytes(out, 404, "Not Found", "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }

    private void handleSseStream(OutputStream out) throws IOException {
        String headers = "HTTP/1.1 200 OK\r\n"
            + "Content-Type: text/event-stream; charset=utf-8\r\n"
            + "Cache-Control: no-cache\r\n"
            + "Connection: keep-alive\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.ISO_8859_1));
        out.flush();

        long lastRev = -1L;
        while (running.get() && sessionManager.isActive()) {
            long currentRev = sessionManager.getRevision();
            if (currentRev != lastRev) {
                lastRev = currentRev;
                String baseUrl = NetworkUtils.buildBaseUrl(hostIp != null ? hostIp : NetworkUtils.detectLocalHostIpv4(), boundPort);
                String payload = sessionManager.serializeRoomInfoJson(baseUrl);
                String event = "data: " + payload + "\n\n";
                out.write(event.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } else {
                out.write(": keepalive\n\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
            }
            try {
                Thread.sleep(900L);
            } catch (InterruptedException ex) {
                break;
            }
        }
    }

    private RoomSessionManager.RoomFileOffer saveIncomingUpload(
        InputStream in,
        String rawName,
        String mimeType,
        long contentLength,
        String senderName,
        String senderId
    ) {
        String cleanName = NetworkUtils.sanitizeFileName(rawName);
        String safeMime = NetworkUtils.guessMimeType(cleanName, mimeType);
        ParallelStreamDispatcher activeDispatcher = this.dispatcher;
        Uri pendingMediaUri = null;
        File pendingLocalFile = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver resolver = appContext.getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, cleanName);
                values.put(MediaStore.Downloads.MIME_TYPE, safeMime);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/A-Kit/Room");
                values.put(MediaStore.Downloads.IS_PENDING, 1);

                Uri inserted = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (inserted == null) {
                    return null;
                }
                pendingMediaUri = inserted;
                long written;
                try (OutputStream fileOut = resolver.openOutputStream(inserted)) {
                    if (fileOut == null) {
                        resolver.delete(inserted, null, null);
                        pendingMediaUri = null;
                        return null;
                    }
                    BoundedInputStream bounded = new BoundedInputStream(in, contentLength);
                    if (activeDispatcher != null) {
                        written = activeDispatcher.copyWithProgress(
                            bounded, fileOut, contentLength, cleanName, "Room Upload", sessionManager, null
                        );
                    } else {
                        written = copyPlain(bounded, fileOut);
                    }
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                resolver.update(inserted, done, null, null);
                pendingMediaUri = null;

                return sessionManager.addFileOffer(
                    cleanName, safeMime, written, senderName, senderId, inserted.toString(), false
                );
            } else {
                File dir = new File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "A-Kit/Room");
                if (!dir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                File target = uniqueFile(dir, cleanName);
                pendingLocalFile = target;
                long written;
                try (OutputStream fileOut = new BufferedOutputStream(new FileOutputStream(target), ParallelStreamDispatcher.STREAM_BUFFER_BYTES)) {
                    BoundedInputStream bounded = new BoundedInputStream(in, contentLength);
                    if (activeDispatcher != null) {
                        written = activeDispatcher.copyWithProgress(
                            bounded, fileOut, contentLength, cleanName, "Room Upload", sessionManager, null
                        );
                    } else {
                        written = copyPlain(bounded, fileOut);
                    }
                }
                pendingLocalFile = null;
                return sessionManager.addFileOffer(
                    target.getName(), safeMime, written, senderName, senderId, target.getAbsolutePath(), true
                );
            }
        } catch (Throwable ignored) {
            if (pendingMediaUri != null) {
                try {
                    appContext.getContentResolver().delete(pendingMediaUri, null, null);
                } catch (Throwable deleteIgnored) {
                }
            }
            if (pendingLocalFile != null && pendingLocalFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                pendingLocalFile.delete();
            }
            return null;
        }
    }

    private void streamOfferToClient(OutputStream out, RoomSessionManager.RoomFileOffer offer, String remoteIp) throws IOException {
        InputStream input;
        if (offer.isLocalPath) {
            File f = new File(offer.localUriOrPath);
            if (!f.exists()) {
                writeBytes(out, 404, "Not Found", "text/plain", "File unavailable".getBytes(StandardCharsets.UTF_8));
                return;
            }
            input = new FileInputStream(f);
        } else {
            input = appContext.getContentResolver().openInputStream(Uri.parse(offer.localUriOrPath));
        }
        if (input == null) {
            writeBytes(out, 404, "Not Found", "text/plain", "File unavailable".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String safeFile = offer.fileName.replace("\"", "_");
        StringBuilder hdr = new StringBuilder(256)
            .append("HTTP/1.1 200 OK\r\n")
            .append("Content-Type: ").append(offer.mimeType).append("\r\n")
            .append("Content-Disposition: inline; filename=\"").append(safeFile).append("\"\r\n");
        if (offer.sizeBytes > 0L) {
            hdr.append("Content-Length: ").append(offer.sizeBytes).append("\r\n");
        }
        hdr.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n");
        out.write(hdr.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.flush();

        ParallelStreamDispatcher activeDispatcher = this.dispatcher;
        try (InputStream bufferedIn = new BufferedInputStream(input, ParallelStreamDispatcher.STREAM_BUFFER_BYTES)) {
            if (activeDispatcher != null) {
                activeDispatcher.copyWithProgress(
                    bufferedIn, out, offer.sizeBytes, offer.fileName,
                    remoteIp.isEmpty() ? "Peer" : remoteIp,
                    sessionManager, null
                );
            } else {
                copyPlain(bufferedIn, out);
            }
            sessionManager.incrementDownloadCount(offer.id);
        }
    }

    private long copyPlain(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[ParallelStreamDispatcher.STREAM_BUFFER_BYTES];
        long total = 0L;
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            total += n;
        }
        out.flush();
        return total;
    }

    private File uniqueFile(File dir, String name) {
        File candidate = new File(dir, name);
        if (!candidate.exists()) {
            return candidate;
        }
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int i = 1;
        while (candidate.exists()) {
            candidate = new File(dir, stem + "_" + i + ext);
            i++;
        }
        return candidate;
    }

    private void writeBytes(OutputStream out, int code, String reason, String contentType, byte[] body) throws IOException {
        String headers = "HTTP/1.1 " + code + " " + reason + "\r\n"
            + "Content-Type: " + contentType + "\r\n"
            + "Content-Length: " + body.length + "\r\n"
            + "Cache-Control: no-store\r\n"
            + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.ISO_8859_1));
        if (body.length > 0) {
            out.write(body);
        }
        out.flush();
    }

    private String readAsciiLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder(128);
        boolean any = false;
        while (true) {
            int b = in.read();
            if (b == -1) {
                return any ? sb.toString() : null;
            }
            any = true;
            if (b == '\n') {
                break;
            }
            if (b != '\r' && sb.length() < 8192) {
                sb.append((char) b);
            }
        }
        return sb.toString();
    }

    private byte[] readFixedBytes(InputStream in, int count) throws IOException {
        byte[] buf = new byte[count];
        int off = 0;
        while (off < count) {
            int n = in.read(buf, off, count - off);
            if (n <= 0) break;
            off += n;
        }
        if (off == count) return buf;
        byte[] trimmed = new byte[off];
        System.arraycopy(buf, 0, trimmed, 0, off);
        return trimmed;
    }

    private Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isEmpty()) {
            return map;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = decodeUrl(pair.substring(0, eq));
                String v = decodeUrl(pair.substring(eq + 1));
                map.put(k, v);
            }
        }
        return map;
    }

    private String decodeUrl(String raw) {
        if (raw == null) {
            return "";
        }
        try {
            return URLDecoder.decode(raw, "UTF-8");
        } catch (Exception ignored) {
            return raw;
        }
    }

    private long parseLong(String raw, long fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private void safeClose(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static final class BoundedInputStream extends InputStream {
        private final InputStream raw;
        private long remaining;

        BoundedInputStream(InputStream raw, long remaining) {
            this.raw = raw;
            this.remaining = remaining;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0L) return -1;
            int b = raw.read();
            if (b >= 0) remaining--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0L) return -1;
            int toRead = (int) Math.min(len, remaining);
            int n = raw.read(b, off, toRead);
            if (n > 0) remaining -= n;
            return n;
        }
    }
}
