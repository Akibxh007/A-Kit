package com.example.feature.drop.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Low-level HTTP/1.1 header, line, query, JSON-escaping, and response utilities used by
 * the embedded Drop and Group Room Java HTTP servers.
 */
public final class HttpHeaderUtils {

    private static final int MAX_HEADER_LINE_LENGTH = 8192;
    private static final int MAX_HEADER_COUNT = 128;

    private static final Pattern BOUNDARY_PATTERN = Pattern.compile(
            "boundary=([^;\\s\"]+|\"[^\"]+\")",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DISPOSITION_FILENAME_PATTERN = Pattern.compile(
            "filename=\"([^\"]+)\"",
            Pattern.CASE_INSENSITIVE
    );

    private HttpHeaderUtils() {
    }

    public static String readAsciiLine(InputStream input) throws IOException {
        StringBuilder sb = new StringBuilder(128);
        boolean sawAny = false;
        while (true) {
            int b = input.read();
            if (b == -1) {
                return sawAny ? sb.toString() : null;
            }
            sawAny = true;
            if (b == '\n') {
                break;
            }
            if (b != '\r' && sb.length() < MAX_HEADER_LINE_LENGTH) {
                sb.append((char) b);
            }
        }
        return sb.toString();
    }

    public static Map<String, String> readHeaders(InputStream input) throws IOException {
        Map<String, String> headers = new HashMap<>(16);
        int count = 0;
        while (count < MAX_HEADER_COUNT) {
            String line = readAsciiLine(input);
            if (line == null || line.isEmpty()) {
                break;
            }
            int colon = line.indexOf(':');
            if (colon > 0) {
                String key = line.substring(0, colon).trim().toLowerCase(Locale.US);
                String value = line.substring(colon + 1).trim();
                headers.put(key, value);
                count++;
            }
        }
        return headers;
    }

    public static byte[] readFixedBytes(InputStream input, int count) throws IOException {
        if (count <= 0) {
            return new byte[0];
        }
        byte[] out = new byte[count];
        int offset = 0;
        while (offset < count) {
            int read = input.read(out, offset, count - offset);
            if (read <= 0) {
                break;
            }
            offset += read;
        }
        return offset == count ? out : Arrays.copyOf(out, offset);
    }

    /**
     * Reads a bounded {@code Transfer-Encoding: chunked} HTTP/1.1 body into memory safely.
     * Parses hex chunk sizes, strips chunk extensions and CRLF terminators, consumes trailers,
     * and enforces {@code maxBytes} strictly to prevent OOM.
     */
    public static byte[] readChunkedBody(InputStream input, int maxBytes) throws IOException {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 4096));
        byte[] scratch = new byte[Math.min(maxBytes, 4096)];

        while (true) {
            String sizeLine = readAsciiLine(input);
            if (sizeLine == null) {
                break;
            }
            int semi = sizeLine.indexOf(';');
            String hex = (semi >= 0 ? sizeLine.substring(0, semi) : sizeLine).trim();
            if (hex.isEmpty()) {
                continue;
            }
            long chunkSize;
            try {
                chunkSize = Long.parseLong(hex, 16);
            } catch (NumberFormatException ignored) {
                break;
            }
            if (chunkSize < 0L) {
                break;
            }
            if (chunkSize == 0L) {
                // Consume optional trailing headers until the terminating empty line.
                while (true) {
                    String trailer = readAsciiLine(input);
                    if (trailer == null || trailer.isEmpty()) {
                        break;
                    }
                }
                break;
            }

            long remaining = chunkSize;
            while (remaining > 0L) {
                int toRead = (int) Math.min(scratch.length, remaining);
                int read = input.read(scratch, 0, toRead);
                if (read <= 0) {
                    return out.toByteArray();
                }
                int spaceLeft = maxBytes - out.size();
                if (spaceLeft > 0) {
                    out.write(scratch, 0, Math.min(read, spaceLeft));
                }
                remaining -= read;
            }
            // Consume CRLF following chunk data.
            readAsciiLine(input);
            if (out.size() >= maxBytes) {
                break;
            }
        }
        return out.toByteArray();
    }

    public static byte[] readRequestBody(
            InputStream input,
            long contentLength,
            boolean isChunked,
            int maxBytes
    ) throws IOException {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        if (isChunked) {
            return readChunkedBody(input, maxBytes);
        }
        int capped = (int) Math.max(0L, Math.min(contentLength, maxBytes));
        return readFixedBytes(input, capped);
    }

    public static long parseContentLength(Map<String, String> headers) {
        String raw = headers.get("content-length");
        if (raw == null) {
            return -1L;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    public static boolean isChunkedTransfer(Map<String, String> headers) {
        String te = headers.get("transfer-encoding");
        return te != null && te.toLowerCase(Locale.US).contains("chunked");
    }

    public static boolean expectsContinue(Map<String, String> headers) {
        String expect = headers.get("expect");
        return expect != null && expect.toLowerCase(Locale.US).contains("100-continue");
    }

    public static String extractMultipartBoundary(String contentType) {
        if (contentType == null) {
            return null;
        }
        if (!contentType.toLowerCase(Locale.US).contains("multipart/form-data")) {
            return null;
        }
        Matcher matcher = BOUNDARY_PATTERN.matcher(contentType);
        if (!matcher.find()) {
            return null;
        }
        String raw = matcher.group(1);
        if (raw == null) {
            return null;
        }
        if (raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
            raw = raw.substring(1, raw.length() - 1);
        }
        return raw.trim().isEmpty() ? null : raw.trim();
    }

    public static String extractDispositionFilename(String contentDisposition) {
        if (contentDisposition == null) {
            return null;
        }
        Matcher matcher = DISPOSITION_FILENAME_PATTERN.matcher(contentDisposition);
        if (!matcher.find()) {
            return null;
        }
        String name = matcher.group(1);
        return (name != null && !name.trim().isEmpty()) ? name.trim() : null;
    }

    public static String urlDecodeSafe(String encoded, String fallback) {
        if (encoded == null) {
            return fallback;
        }
        try {
            return URLDecoder.decode(encoded, "UTF-8");
        } catch (Exception ignored) {
            return fallback != null ? fallback : encoded;
        }
    }

    public static String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            switch (ch) {
                case '\\':
                    sb.append("\\\\");
                    break;
                case '"':
                    sb.append("\\\"");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (ch < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
            }
        }
        return sb.toString();
    }

    public static String sanitizeDispositionFilename(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "download";
        }
        return fileName
                .replace("\"", "_")
                .replace("\r", "")
                .replace("\n", "")
                .replace("\\", "_")
                .replace("/", "_");
    }

    public static void writeContinue(OutputStream output) throws IOException {
        output.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
        output.flush();
    }

    public static void writeSimpleResponse(
            OutputStream output,
            int statusCode,
            String reason,
            String contentType,
            byte[] body
    ) throws IOException {
        byte[] payload = body != null ? body : new byte[0];
        String headers = "HTTP/1.1 " + statusCode + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + payload.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "Connection: close\r\n\r\n";
        output.write(headers.getBytes(StandardCharsets.ISO_8859_1));
        if (payload.length > 0) {
            output.write(payload);
        }
        output.flush();
    }
}
