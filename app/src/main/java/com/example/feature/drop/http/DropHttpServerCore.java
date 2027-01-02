package com.example.feature.drop.http;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;

import com.example.feature.drop.DropFileItem;
import com.example.feature.drop.DropHubCoordinator;
import com.example.feature.drop.DropTransferProgress;
import com.example.feature.drop.DropWebPortalHtml;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java embedded HTTP/1.1 server core for Universal Drop.
 *
 * Streams multi-GB uploads and downloads directly in 64KB chunks with zero RAM buffering,
 * supports HTTP/1.1 chunked encoding, multipart/form-data streaming, Expect: 100-continue,
 * and serves external offline Liquid Glass portal assets from {@code assets/web/}.
 */
public final class DropHttpServerCore {

    public static final int DEFAULT_PORT = 8080;
    public static final int STREAM_BUFFER_SIZE = DropHubCoordinator.STREAM_BUFFER_SIZE;
    private static final int HEADER_READ_TIMEOUT_MS = 15_000;
    private static final int UPLOAD_IDLE_TIMEOUT_MS = 30_000;
    private static final long MAX_UPLOAD_BYTES = 16L * 1024L * 1024L * 1024L; // 16 GB max
    private static final long MAX_SNIPPET_BYTES = 64L * 1024L;
    private static final long ACTIVITY_TOUCH_BYTES = 4L * 1024L * 1024L;

    private DropHttpServerCore() {
    }

    public static ServerSocket bindAvailablePort(int basePort, int range) {
        InetAddress wildcard;
        try {
            wildcard = InetAddress.getByName("0.0.0.0");
        } catch (IOException ex) {
            return null;
        }
        for (int port = basePort; port <= basePort + range; port++) {
            ServerSocket candidate = null;
            try {
                candidate = new ServerSocket();
                candidate.setReuseAddress(true);
                candidate.bind(new InetSocketAddress(wildcard, port), 50);
                return candidate;
            } catch (IOException ignored) {
                if (candidate != null) {
                    try {
                        candidate.close();
                    } catch (IOException closeIgnored) {
                        // ignore
                    }
                }
            }
        }
        return null;
    }

    public static void handleClient(Context appContext, Socket socket) {
        try (Socket client = socket) {
            client.setSoTimeout(HEADER_READ_TIMEOUT_MS);
            client.setTcpNoDelay(true);
            client.setReceiveBufferSize(STREAM_BUFFER_SIZE);
            client.setSendBufferSize(STREAM_BUFFER_SIZE);

            String remoteIp = client.getInetAddress() != null
                    ? client.getInetAddress().getHostAddress()
                    : null;
            DropHubCoordinator.INSTANCE.recordClientActivity(remoteIp);

            BufferedInputStream input = new BufferedInputStream(client.getInputStream(), STREAM_BUFFER_SIZE);
            BufferedOutputStream output = new BufferedOutputStream(client.getOutputStream(), STREAM_BUFFER_SIZE);

            String requestLine = HttpHeaderUtils.readAsciiLine(input);
            if (requestLine == null) {
                return;
            }
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                return;
            }
            String method = parts[0].toUpperCase(Locale.US);
            String fullTarget = parts[1];
            int qIdx = fullTarget.indexOf('?');
            String rawPath = qIdx >= 0 ? fullTarget.substring(0, qIdx) : fullTarget;

            Map<String, String> headers = HttpHeaderUtils.readHeaders(input);

            if (HttpHeaderUtils.expectsContinue(headers)) {
                HttpHeaderUtils.writeContinue(output);
            }

            long contentLength = HttpHeaderUtils.parseContentLength(headers);
            boolean isChunked = HttpHeaderUtils.isChunkedTransfer(headers);

            routeRequest(appContext, client, input, output, method, rawPath, headers, contentLength, isChunked, remoteIp);
        } catch (Exception ignored) {
            // Connection reset or peer disconnected safely
        }
    }

    private static void routeRequest(
            Context appContext,
            Socket client,
            BufferedInputStream input,
            BufferedOutputStream output,
            String method,
            String rawPath,
            Map<String, String> headers,
            long contentLength,
            boolean isChunked,
            String remoteIp
    ) throws IOException {
        if ("OPTIONS".equals(method)) {
            HttpHeaderUtils.writeSimpleResponse(output, 204, "No Content", "text/plain", new byte[0]);
            return;
        }

        if ("GET".equals(method) && ("/".equals(rawPath) || "/index.html".equals(rawPath))) {
            String html = DropWebPortalHtml.INSTANCE.renderIndex(appContext, resolveDeviceDisplayName());
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    200,
                    "OK",
                    "text/html; charset=utf-8",
                    html.getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        if ("GET".equals(method) && "/styles.css".equals(rawPath)) {
            serveAsset(appContext, output, "styles.css", "text/css; charset=utf-8");
            return;
        }

        if ("GET".equals(method) && "/app.js".equals(rawPath)) {
            serveAsset(appContext, output, "app.js", "application/javascript; charset=utf-8");
            return;
        }

        if ("GET".equals(method) && "/api/ping".equals(rawPath)) {
            String safeDevice = HttpHeaderUtils.escapeJson(resolveDeviceDisplayName());
            String json = "{\"status\":\"ok\",\"device\":\"" + safeDevice + "\"}";
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    200,
                    "OK",
                    "application/json; charset=utf-8",
                    json.getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        if ("GET".equals(method) && "/api/state".equals(rawPath)) {
            String json = DropHubCoordinator.INSTANCE.serializePortalStateJson();
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    200,
                    "OK",
                    "application/json; charset=utf-8",
                    json.getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        if ("POST".equals(method) && "/api/snippets".equals(rawPath)) {
            byte[] bodyBytes = HttpHeaderUtils.readRequestBody(input, contentLength, isChunked, (int) MAX_SNIPPET_BYTES);
            String text = new String(bodyBytes, StandardCharsets.UTF_8);
            DropHubCoordinator.INSTANCE.addSnippetFromBrowser(text, remoteIp);
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    200,
                    "OK",
                    "application/json; charset=utf-8",
                    "{\"ok\":true}".getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        if ("POST".equals(method) && "/api/upload".equals(rawPath)) {
            handleUpload(appContext, client, input, output, headers, contentLength, isChunked);
            return;
        }

        if ("GET".equals(method) && rawPath.startsWith("/api/files/")) {
            String encodedId = rawPath.substring("/api/files/".length());
            String fileId = HttpHeaderUtils.urlDecodeSafe(encodedId, "");
            DropFileItem fileItem = DropHubCoordinator.INSTANCE.findFileById(fileId);
            if (fileItem == null) {
                HttpHeaderUtils.writeSimpleResponse(
                        output,
                        404,
                        "Not Found",
                        "text/plain",
                        "File not found".getBytes(StandardCharsets.UTF_8)
                );
                return;
            }
            client.setSoTimeout(UPLOAD_IDLE_TIMEOUT_MS);
            streamFileResponse(appContext, output, fileItem);
            return;
        }

        HttpHeaderUtils.writeSimpleResponse(
                output,
                404,
                "Not Found",
                "text/plain",
                "Not Found".getBytes(StandardCharsets.UTF_8)
        );
    }

    private static void serveAsset(
            Context appContext,
            OutputStream output,
            String assetName,
            String contentType
    ) throws IOException {
        byte[] bytes = DropWebPortalHtml.INSTANCE.readAssetBytes(appContext, assetName);
        if (bytes != null) {
            HttpHeaderUtils.writeSimpleResponse(output, 200, "OK", contentType, bytes);
        } else {
            HttpHeaderUtils.writeSimpleResponse(output, 404, "Not Found", "text/plain", new byte[0]);
        }
    }

    private static void handleUpload(
            Context appContext,
            Socket client,
            BufferedInputStream input,
            BufferedOutputStream output,
            Map<String, String> headers,
            long contentLength,
            boolean isChunked
    ) throws IOException {
        if (!isChunked && (contentLength <= 0L || contentLength > MAX_UPLOAD_BYTES)) {
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    413,
                    "Payload Too Large",
                    "application/json",
                    "{\"ok\":false,\"error\":\"Invalid file size\"}".getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        client.setSoTimeout(UPLOAD_IDLE_TIMEOUT_MS);

        String encodedName = headers.get("x-file-name");
        if (encodedName == null || encodedName.trim().isEmpty()) {
            encodedName = "Upload_" + System.currentTimeMillis() + ".bin";
        }
        String fileName = HttpHeaderUtils.urlDecodeSafe(encodedName, encodedName);
        String mimeType = headers.get("x-mime-type");
        if (mimeType == null || mimeType.trim().isEmpty()) {
            mimeType = MimeTypeResolver.resolve(fileName, null);
        }

        InputStream rawBodyStream = isChunked ? new HttpChunkedInputStream(input) : input;
        long expectedBytes = isChunked ? -1L : contentLength;

        String contentTypeHeader = headers.get("content-type");
        String boundary = HttpHeaderUtils.extractMultipartBoundary(contentTypeHeader);

        DropFileItem saved;
        try {
            if (boundary != null) {
                saved = handleMultipartStreamingUpload(appContext, rawBodyStream, boundary, fileName, mimeType, expectedBytes);
            } else {
                saved = DropHubCoordinator.INSTANCE.saveIncomingHostUpload(
                        appContext,
                        fileName,
                        mimeType,
                        rawBodyStream,
                        expectedBytes
                );
            }
        } finally {
            DropHubCoordinator.INSTANCE.clearHostTransfer();
        }

        if (saved != null) {
            String safeId = HttpHeaderUtils.escapeJson(saved.getId());
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    200,
                    "OK",
                    "application/json; charset=utf-8",
                    ("{\"ok\":true,\"id\":\"" + safeId + "\"}").getBytes(StandardCharsets.UTF_8)
            );
        } else {
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    500,
                    "Internal Server Error",
                    "application/json",
                    "{\"ok\":false}".getBytes(StandardCharsets.UTF_8)
            );
        }
    }

    private static DropFileItem handleMultipartStreamingUpload(
            Context appContext,
            InputStream bodyStream,
            String boundary,
            String fallbackFileName,
            String fallbackMimeType,
            long expectedBytes
    ) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(bodyStream, STREAM_BUFFER_SIZE);
        String startBoundary = "--" + boundary;

        String line = HttpHeaderUtils.readAsciiLine(buffered);
        while (line != null && !line.startsWith(startBoundary)) {
            line = HttpHeaderUtils.readAsciiLine(buffered);
        }
        if (line == null || line.startsWith(startBoundary + "--")) {
            return null;
        }

        String partFileName = fallbackFileName;
        String partMimeType = fallbackMimeType;
        while (true) {
            String hLine = HttpHeaderUtils.readAsciiLine(buffered);
            if (hLine == null || hLine.isEmpty()) {
                break;
            }
            String lower = hLine.toLowerCase(Locale.US);
            if (lower.startsWith("content-disposition:")) {
                String extracted = HttpHeaderUtils.extractDispositionFilename(hLine);
                if (extracted != null) {
                    partFileName = extracted;
                }
            } else if (lower.startsWith("content-type:")) {
                int colon = hLine.indexOf(':');
                if (colon >= 0) {
                    String val = hLine.substring(colon + 1).trim();
                    if (!val.isEmpty()) {
                        partMimeType = val;
                    }
                }
            }
        }

        String resolvedMime = MimeTypeResolver.resolve(partFileName, partMimeType);
        byte[] boundaryMarker = ("\r\n--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        MultipartBoundaryInputStream partStream = new MultipartBoundaryInputStream(buffered, boundaryMarker, STREAM_BUFFER_SIZE);

        return DropHubCoordinator.INSTANCE.saveIncomingHostUpload(
                appContext,
                partFileName,
                resolvedMime,
                partStream,
                expectedBytes > 0L ? -1L : expectedBytes
        );
    }

    private static void streamFileResponse(
            Context appContext,
            OutputStream output,
            DropFileItem item
    ) throws IOException {
        InputStream stream = DropHubCoordinator.INSTANCE.openFileInputStream(appContext, item);
        if (stream == null) {
            HttpHeaderUtils.writeSimpleResponse(
                    output,
                    404,
                    "Not Found",
                    "text/plain",
                    "File unavailable".getBytes(StandardCharsets.UTF_8)
            );
            return;
        }

        String safeDispositionName = HttpHeaderUtils.sanitizeDispositionFilename(item.getFileName());
        long resolvedSize = DropHubCoordinator.INSTANCE.resolveFileSizeBytes(appContext, item);
        String resolvedMime = MimeTypeResolver.resolve(item.getFileName(), item.getMimeType());

        DropHubCoordinator.INSTANCE.updateHostTransfer(
                new DropTransferProgress(item.getFileName(), true, 0L, resolvedSize, 0f)
        );
        try (InputStream input = stream) {
            StringBuilder headerBuilder = new StringBuilder(256);
            headerBuilder.append("HTTP/1.1 200 OK\r\n");
            headerBuilder.append("Content-Type: ").append(resolvedMime).append("\r\n");
            headerBuilder.append("Content-Disposition: inline; filename=\"").append(safeDispositionName).append("\"\r\n");
            if (resolvedSize > 0L) {
                headerBuilder.append("Content-Length: ").append(resolvedSize).append("\r\n");
            }
            headerBuilder.append("Cache-Control: no-store\r\n");
            headerBuilder.append("Connection: close\r\n\r\n");

            output.write(headerBuilder.toString().getBytes(StandardCharsets.ISO_8859_1));
            output.flush();

            byte[] buffer = new byte[STREAM_BUFFER_SIZE];
            long totalSent = 0L;
            long sinceTouch = 0L;
            long startTimeMs = SystemClock.elapsedRealtime();
            long lastEmitTimeMs = startTimeMs;

            while (true) {
                int read = input.read(buffer);
                if (read <= 0) {
                    break;
                }
                output.write(buffer, 0, read);
                totalSent += read;
                sinceTouch += read;

                if (sinceTouch >= ACTIVITY_TOUCH_BYTES) {
                    sinceTouch = 0L;
                    DropHubCoordinator.INSTANCE.touchActivity();
                }

                long now = SystemClock.elapsedRealtime();
                if (now - lastEmitTimeMs >= DropHubCoordinator.PROGRESS_EMIT_INTERVAL_MS) {
                    float elapsedSec = Math.max(1L, now - startTimeMs) / 1000f;
                    DropHubCoordinator.INSTANCE.updateHostTransfer(
                            new DropTransferProgress(
                                    item.getFileName(),
                                    true,
                                    totalSent,
                                    resolvedSize,
                                    totalSent / elapsedSec
                            )
                    );
                    lastEmitTimeMs = now;
                }
            }
            output.flush();
            DropHubCoordinator.INSTANCE.touchActivity();
        } finally {
            DropHubCoordinator.INSTANCE.clearHostTransfer();
        }
    }

    public static String resolveDeviceDisplayName() {
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER.trim() : "";
        if (!manufacturer.isEmpty()) {
            char first = manufacturer.charAt(0);
            if (Character.isLowerCase(first)) {
                manufacturer = Character.toTitleCase(first) + manufacturer.substring(1);
            }
        }
        String model = Build.MODEL != null ? Build.MODEL.trim() : "";
        if (model.toLowerCase(Locale.US).startsWith(manufacturer.toLowerCase(Locale.US))) {
            return model;
        }
        return (manufacturer + " " + model).trim();
    }
}
