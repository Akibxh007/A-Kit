package com.example.feature.drop.http;

import java.io.IOException;
import java.io.InputStream;

/**
 * Zero-buffering HTTP/1.1 {@code Transfer-Encoding: chunked} streaming decoder so clients using
 * chunked streaming can upload multi-GB files directly to disk with minimal RAM overhead.
 */
public final class HttpChunkedInputStream extends InputStream {

    private static final int MAX_LINE_LEN = 1024;

    private final InputStream raw;
    private long currentChunkRemaining = 0L;
    private boolean finished = false;

    public HttpChunkedInputStream(InputStream raw) {
        this.raw = raw;
    }

    @Override
    public int read() throws IOException {
        byte[] single = new byte[1];
        int n = read(single, 0, 1);
        return n == 1 ? (single[0] & 0xFF) : -1;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (finished) {
            return -1;
        }
        if (len == 0) {
            return 0;
        }

        while (currentChunkRemaining == 0L) {
            String sizeLine = readLine();
            if (sizeLine == null) {
                finished = true;
                return -1;
            }
            int semi = sizeLine.indexOf(';');
            String hex = (semi >= 0 ? sizeLine.substring(0, semi) : sizeLine).trim();
            if (hex.isEmpty()) {
                continue;
            }
            long chunkSize;
            try {
                chunkSize = Long.parseLong(hex, 16);
            } catch (NumberFormatException ex) {
                finished = true;
                return -1;
            }
            if (chunkSize <= 0L) {
                // Consume trailing headers until blank line
                while (true) {
                    String trailer = readLine();
                    if (trailer == null || trailer.isEmpty()) {
                        break;
                    }
                }
                finished = true;
                return -1;
            }
            currentChunkRemaining = chunkSize;
        }

        int toRead = (int) Math.min(len, currentChunkRemaining);
        int read = raw.read(b, off, toRead);
        if (read <= 0) {
            finished = true;
            return -1;
        }
        currentChunkRemaining -= read;
        if (currentChunkRemaining == 0L) {
            // Consume CRLF terminating this chunk
            readLine();
        }
        return read;
    }

    private String readLine() throws IOException {
        StringBuilder sb = new StringBuilder(32);
        boolean sawAny = false;
        while (true) {
            int ch = raw.read();
            if (ch == -1) {
                return sawAny ? sb.toString() : null;
            }
            sawAny = true;
            if (ch == '\n') {
                break;
            }
            if (ch != '\r' && sb.length() < MAX_LINE_LEN) {
                sb.append((char) ch);
            }
        }
        return sb.toString();
    }
}
