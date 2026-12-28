package com.example.feature.drop.room;

import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded Java thread-pool dispatcher that streams files in parallel across connected
 * Group Room peers with buffered 64KB zero-RAM-buffering I/O and live progress callbacks.
 */
public final class ParallelStreamDispatcher {

    public static final int STREAM_BUFFER_BYTES = 65_536;
    private static final long PROGRESS_INTERVAL_MS = 140L;

    public interface StreamProgressListener {
        void onProgress(String transferId, long bytesSent, long totalBytes, double speedBytesPerSec, boolean completed, boolean failed);
    }

    private final ExecutorService connectionPool;
    private final ExecutorService transferPool;
    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    public ParallelStreamDispatcher(int maxConnections, int maxParallelTransfers) {
        int safeConn = Math.max(4, Math.min(maxConnections, 32));
        int safeXfer = Math.max(2, Math.min(maxParallelTransfers, 12));
        this.connectionPool = Executors.newFixedThreadPool(safeConn, r -> {
            Thread t = new Thread(r, "akit-room-conn");
            t.setDaemon(true);
            return t;
        });
        this.transferPool = Executors.newFixedThreadPool(safeXfer, r -> {
            Thread t = new Thread(r, "akit-room-stream");
            t.setDaemon(true);
            return t;
        });
    }

    public boolean submitConnection(Runnable task) {
        if (shutdown.get() || task == null) {
            return false;
        }
        try {
            connectionPool.execute(task);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean submitTransfer(Runnable task) {
        if (shutdown.get() || task == null) {
            return false;
        }
        try {
            transferPool.execute(task);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Streams bytes from {@code input} to {@code output} using a 64KB buffer, reporting live
     * throughput roughly every 140ms without buffering the full file in memory.
     */
    public long copyWithProgress(
        InputStream input,
        OutputStream output,
        long expectedTotalBytes,
        String fileName,
        String targetLabel,
        RoomSessionManager sessionManager,
        StreamProgressListener listener
    ) throws IOException {
        String transferId = "tx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        byte[] buffer = new byte[STREAM_BUFFER_BYTES];
        long totalSent = 0L;
        long startMs = SystemClock.elapsedRealtime();
        long lastEmitMs = startMs;

        emit(sessionManager, listener, transferId, fileName, targetLabel, 0L, expectedTotalBytes, 0.0, false, false);
        try {
            int read;
            while (!shutdown.get() && (read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                output.write(buffer, 0, read);
                totalSent += read;
                long now = SystemClock.elapsedRealtime();
                if (now - lastEmitMs >= PROGRESS_INTERVAL_MS) {
                    double sec = Math.max(1L, now - startMs) / 1000.0;
                    double speed = totalSent / sec;
                    emit(sessionManager, listener, transferId, fileName, targetLabel, totalSent, expectedTotalBytes, speed, false, false);
                    lastEmitMs = now;
                }
            }
            output.flush();
            double sec = Math.max(1L, SystemClock.elapsedRealtime() - startMs) / 1000.0;
            long finalTotal = expectedTotalBytes > 0L ? expectedTotalBytes : totalSent;
            emit(sessionManager, listener, transferId, fileName, targetLabel, totalSent, finalTotal, totalSent / sec, true, false);
            return totalSent;
        } catch (IOException ex) {
            emit(sessionManager, listener, transferId, fileName, targetLabel, totalSent, expectedTotalBytes, 0.0, false, true);
            throw ex;
        }
    }

    private void emit(
        RoomSessionManager sessionManager,
        StreamProgressListener listener,
        String transferId,
        String fileName,
        String targetLabel,
        long bytes,
        long total,
        double speed,
        boolean completed,
        boolean failed
    ) {
        if (sessionManager != null) {
            sessionManager.updateTransfer(new RoomSessionManager.ActiveTransferStatus(
                transferId, fileName, targetLabel, bytes, total, speed, completed, failed
            ));
        }
        if (listener != null) {
            listener.onProgress(transferId, bytes, total, speed, completed, failed);
        }
    }

    public void shutdownNow() {
        if (shutdown.compareAndSet(false, true)) {
            connectionPool.shutdownNow();
            transferPool.shutdownNow();
        }
    }
}
