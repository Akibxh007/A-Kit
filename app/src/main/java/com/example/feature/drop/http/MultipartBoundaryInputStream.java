package com.example.feature.drop.http;

import java.io.IOException;
import java.io.InputStream;

/**
 * Streaming multipart boundary reader that emits file payload bytes directly in fixed chunks
 * while holding only a small tail window ({@code marker.length} bytes) in memory.
 */
public final class MultipartBoundaryInputStream extends InputStream {

    private final InputStream source;
    private final byte[] marker;
    private final byte[] ring;
    private int start = 0;
    private int end = 0;
    private boolean eofReached = false;
    private boolean markerHit = false;

    public MultipartBoundaryInputStream(InputStream source, byte[] marker, int bufferSize) {
        this.source = source;
        this.marker = marker;
        this.ring = new byte[Math.max(4096, bufferSize) + marker.length];
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int n = read(one, 0, 1);
        return n == 1 ? (one[0] & 0xFF) : -1;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (markerHit && start >= end) {
            return -1;
        }
        if (len == 0) {
            return 0;
        }

        while (true) {
            int available = end - start;
            if (!markerHit && available < marker.length && !eofReached) {
                refill();
            }
            int currentAvail = end - start;
            if (currentAvail <= 0) {
                return -1;
            }

            int matchIdx = !markerHit ? findMarker(ring, start, end, marker) : -1;
            if (matchIdx >= 0) {
                markerHit = true;
                int emitCount = Math.min(len, matchIdx - start);
                if (emitCount > 0) {
                    System.arraycopy(ring, start, b, off, emitCount);
                    start += emitCount;
                    return emitCount;
                }
                start = end;
                return -1;
            }

            int safeEmit = (eofReached || markerHit)
                    ? currentAvail
                    : Math.max(0, currentAvail - marker.length);
            if (safeEmit > 0) {
                int toCopy = Math.min(len, safeEmit);
                System.arraycopy(ring, start, b, off, toCopy);
                start += toCopy;
                return toCopy;
            }
            if (eofReached) {
                return -1;
            }
            refill();
        }
    }

    private void refill() throws IOException {
        int remaining = end - start;
        if (start > 0 && remaining > 0) {
            System.arraycopy(ring, start, ring, 0, remaining);
        }
        start = 0;
        end = remaining;
        int space = ring.length - end;
        if (space <= 0) {
            return;
        }
        int read = source.read(ring, end, space);
        if (read <= 0) {
            eofReached = true;
        } else {
            end += read;
        }
    }

    private static int findMarker(byte[] buf, int from, int to, byte[] needle) {
        int limit = to - needle.length;
        if (limit < from) {
            return -1;
        }
        byte first = needle[0];
        for (int i = from; i <= limit; i++) {
            if (buf[i] == first) {
                int j = 1;
                while (j < needle.length && buf[i + j] == needle[j]) {
                    j++;
                }
                if (j == needle.length) {
                    return i;
                }
            }
        }
        return -1;
    }
}
