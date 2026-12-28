package com.example.feature.drop.room;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe temporary session state manager for A-Kit offline Group Rooms.
 * Stores active peers, offered files, clipboard snippets, and parallel transfer progress.
 * Calling {@link #closeAndWipe()} immediately erases all session metadata leaving zero trace.
 */
public final class RoomSessionManager {

    public interface SessionListener {
        void onSessionChanged(RoomSnapshot snapshot);
    }

    public static final class RoomMember {
        public final String id;
        public final String name;
        public final String ipAddress;
        public final boolean isBrowser;
        public final long joinedAtMs;
        public volatile long lastSeenMs;

        RoomMember(String id, String name, String ipAddress, boolean isBrowser, long now) {
            this.id = id;
            this.name = name;
            this.ipAddress = ipAddress;
            this.isBrowser = isBrowser;
            this.joinedAtMs = now;
            this.lastSeenMs = now;
        }
    }

    public static final class RoomFileOffer {
        public final String id;
        public final String fileName;
        public final String mimeType;
        public final long sizeBytes;
        public final String senderName;
        public final String senderId;
        public final String localUriOrPath;
        public final boolean isLocalPath;
        public final long createdAtMs;
        public volatile int downloadCount;

        public RoomFileOffer(
            String id,
            String fileName,
            String mimeType,
            long sizeBytes,
            String senderName,
            String senderId,
            String localUriOrPath,
            boolean isLocalPath,
            long createdAtMs
        ) {
            this.id = id;
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.senderName = senderName;
            this.senderId = senderId;
            this.localUriOrPath = localUriOrPath;
            this.isLocalPath = isLocalPath;
            this.createdAtMs = createdAtMs;
            this.downloadCount = 0;
        }

        public boolean isImage() {
            return mimeType != null && mimeType.toLowerCase(Locale.US).startsWith("image/");
        }
    }

    public static final class RoomSnippet {
        public final String id;
        public final String text;
        public final String sender;
        public final long timestampMs;

        RoomSnippet(String id, String text, String sender, long timestampMs) {
            this.id = id;
            this.text = text;
            this.sender = sender;
            this.timestampMs = timestampMs;
        }
    }

    public static final class ActiveTransferStatus {
        public final String transferId;
        public final String fileName;
        public final String targetLabel;
        public final long bytesTransferred;
        public final long totalBytes;
        public final double speedBytesPerSec;
        public final boolean completed;
        public final boolean failed;

        public ActiveTransferStatus(
            String transferId,
            String fileName,
            String targetLabel,
            long bytesTransferred,
            long totalBytes,
            double speedBytesPerSec,
            boolean completed,
            boolean failed
        ) {
            this.transferId = transferId;
            this.fileName = fileName;
            this.targetLabel = targetLabel;
            this.bytesTransferred = bytesTransferred;
            this.totalBytes = totalBytes;
            this.speedBytesPerSec = speedBytesPerSec;
            this.completed = completed;
            this.failed = failed;
        }

        public float progressFraction() {
            if (totalBytes <= 0L) {
                return completed ? 1f : 0f;
            }
            float p = (float) bytesTransferred / (float) totalBytes;
            return Math.max(0f, Math.min(1f, p));
        }
    }

    public static final class RoomSnapshot {
        public final boolean active;
        public final String roomCode;
        public final String roomName;
        public final String hostName;
        public final boolean allowMembersToSend;
        public final long revision;
        public final List<RoomMember> members;
        public final List<RoomFileOffer> files;
        public final List<RoomSnippet> snippets;
        public final List<ActiveTransferStatus> transfers;

        RoomSnapshot(
            boolean active,
            String roomCode,
            String roomName,
            String hostName,
            boolean allowMembersToSend,
            long revision,
            List<RoomMember> members,
            List<RoomFileOffer> files,
            List<RoomSnippet> snippets,
            List<ActiveTransferStatus> transfers
        ) {
            this.active = active;
            this.roomCode = roomCode;
            this.roomName = roomName;
            this.hostName = hostName;
            this.allowMembersToSend = allowMembersToSend;
            this.revision = revision;
            this.members = members;
            this.files = files;
            this.snippets = snippets;
            this.transfers = transfers;
        }

        public int totalDeviceCount() {
            return active ? (members.size() + 1) : 0;
        }
    }

    private static final long MEMBER_TIMEOUT_MS = 35_000L;
    private static final int MAX_FILES = 120;
    private static final int MAX_SNIPPETS = 60;

    private final AtomicBoolean active = new AtomicBoolean(false);
    private final AtomicBoolean allowMembersToSend = new AtomicBoolean(true);
    private final AtomicLong revision = new AtomicLong(1L);

    private volatile String roomCode = "";
    private volatile String roomName = "";
    private volatile String hostName = "";

    private final ConcurrentHashMap<String, RoomMember> members = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<RoomFileOffer> files = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<RoomSnippet> snippets = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, ActiveTransferStatus> transfers = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<SessionListener> listeners = new CopyOnWriteArrayList<>();

    public void addListener(SessionListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(SessionListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public synchronized String openNewRoom(String hostDisplayName, String customRoomName) {
        closeAndWipeInternal(false);
        this.roomCode = NetworkUtils.generateRoomCode();
        this.hostName = (hostDisplayName == null || hostDisplayName.trim().isEmpty())
            ? "Host Device" : hostDisplayName.trim();
        this.roomName = (customRoomName == null || customRoomName.trim().isEmpty())
            ? this.hostName + " Room" : customRoomName.trim();
        this.allowMembersToSend.set(true);
        this.active.set(true);
        notifyChanged();
        return this.roomCode;
    }

    public boolean isActive() {
        return active.get();
    }

    public String getRoomCode() {
        return roomCode;
    }

    public String getRoomName() {
        return roomName;
    }

    public String getHostName() {
        return hostName;
    }

    public boolean isAllowMembersToSend() {
        return allowMembersToSend.get();
    }

    public void setAllowMembersToSend(boolean allowed) {
        allowMembersToSend.set(allowed);
        notifyChanged();
    }

    public long getRevision() {
        return revision.get();
    }

    public RoomMember registerOrTouchMember(String id, String name, String ip, boolean isBrowser) {
        if (!active.get()) {
            return null;
        }
        long now = System.currentTimeMillis();
        String safeId = (id == null || id.trim().isEmpty())
            ? "peer_" + Math.abs((ip == null ? UUID.randomUUID().toString() : ip).hashCode())
            : id.trim();
        String safeName = (name == null || name.trim().isEmpty())
            ? (isBrowser ? "Browser (" + (ip == null ? "LAN" : ip) + ")" : "Peer (" + (ip == null ? "LAN" : ip) + ")")
            : name.trim();
        RoomMember existing = members.get(safeId);
        if (existing != null) {
            existing.lastSeenMs = now;
            return existing;
        }
        RoomMember created = new RoomMember(safeId, safeName, ip == null ? "" : ip, isBrowser, now);
        members.put(safeId, created);
        pruneExpiredMembers(now);
        notifyChanged();
        return created;
    }

    public void touchMemberByIp(String ip, boolean isBrowser) {
        if (!active.get() || ip == null || ip.trim().isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (RoomMember member : members.values()) {
            if (ip.equals(member.ipAddress)) {
                member.lastSeenMs = now;
                return;
            }
        }
        registerOrTouchMember("ip_" + ip.replace('.', '_'), null, ip, isBrowser);
    }

    public void removeMember(String memberId) {
        if (memberId != null && members.remove(memberId) != null) {
            notifyChanged();
        }
    }

    public void pruneExpiredMembers(long nowMs) {
        boolean removed = false;
        for (Map.Entry<String, RoomMember> entry : members.entrySet()) {
            if (nowMs - entry.getValue().lastSeenMs > MEMBER_TIMEOUT_MS) {
                members.remove(entry.getKey());
                removed = true;
            }
        }
        if (removed) {
            notifyChanged();
        }
    }

    public RoomFileOffer addFileOffer(
        String rawName,
        String mimeType,
        long sizeBytes,
        String senderName,
        String senderId,
        String localUriOrPath,
        boolean isLocalPath
    ) {
        if (!active.get()) {
            return null;
        }
        String cleanName = NetworkUtils.sanitizeFileName(rawName);
        String safeMime = NetworkUtils.guessMimeType(cleanName, mimeType);
        String id = "rm_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        RoomFileOffer offer = new RoomFileOffer(
            id,
            cleanName,
            safeMime,
            Math.max(0L, sizeBytes),
            (senderName == null || senderName.trim().isEmpty()) ? hostName : senderName.trim(),
            senderId == null ? "host" : senderId,
            localUriOrPath,
            isLocalPath,
            System.currentTimeMillis()
        );
        files.add(0, offer);
        while (files.size() > MAX_FILES) {
            files.remove(files.size() - 1);
        }
        notifyChanged();
        return offer;
    }

    public RoomFileOffer findFileOffer(String id) {
        if (id == null) {
            return null;
        }
        for (RoomFileOffer offer : files) {
            if (id.equals(offer.id)) {
                return offer;
            }
        }
        return null;
    }

    public void incrementDownloadCount(String fileId) {
        RoomFileOffer offer = findFileOffer(fileId);
        if (offer != null) {
            offer.downloadCount += 1;
            notifyChanged();
        }
    }

    public RoomSnippet addSnippet(String text, String sender) {
        if (!active.get() || text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        RoomSnippet snip = new RoomSnippet(
            "rs_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8),
            trimmed,
            (sender == null || sender.trim().isEmpty()) ? hostName : sender.trim(),
            System.currentTimeMillis()
        );
        snippets.add(0, snip);
        while (snippets.size() > MAX_SNIPPETS) {
            snippets.remove(snippets.size() - 1);
        }
        notifyChanged();
        return snip;
    }

    public void updateTransfer(ActiveTransferStatus status) {
        if (status == null) {
            return;
        }
        transfers.put(status.transferId, status);
        if (status.completed || status.failed) {
            if (transfers.size() > 24) {
                pruneFinishedTransfers();
            }
        }
        notifyChanged();
    }

    private void pruneFinishedTransfers() {
        for (Map.Entry<String, ActiveTransferStatus> entry : transfers.entrySet()) {
            if (entry.getValue().completed || entry.getValue().failed) {
                transfers.remove(entry.getKey());
            }
        }
    }

    public synchronized void closeAndWipe() {
        closeAndWipeInternal(true);
    }

    private void closeAndWipeInternal(boolean notify) {
        active.set(false);
        roomCode = "";
        roomName = "";
        hostName = "";
        members.clear();
        files.clear();
        snippets.clear();
        transfers.clear();
        if (notify) {
            notifyChanged();
        }
    }

    public RoomSnapshot snapshot() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, RoomMember> entry : members.entrySet()) {
            if (now - entry.getValue().lastSeenMs > MEMBER_TIMEOUT_MS) {
                members.remove(entry.getKey());
            }
        }
        return new RoomSnapshot(
            active.get(),
            roomCode,
            roomName,
            hostName,
            allowMembersToSend.get(),
            revision.get(),
            Collections.unmodifiableList(new ArrayList<>(members.values())),
            Collections.unmodifiableList(new ArrayList<>(files)),
            Collections.unmodifiableList(new ArrayList<>(snippets)),
            Collections.unmodifiableList(new ArrayList<>(transfers.values()))
        );
    }

    public String serializeRoomInfoJson(String baseUrl) {
        RoomSnapshot snap = snapshot();
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);
        StringBuilder sb = new StringBuilder(1024);
        sb.append('{');
        sb.append("\"mode\":\"room\",");
        sb.append("\"active\":").append(snap.active).append(',');
        sb.append("\"roomCode\":\"").append(NetworkUtils.escapeJson(snap.roomCode)).append("\",");
        sb.append("\"roomName\":\"").append(NetworkUtils.escapeJson(snap.roomName)).append("\",");
        sb.append("\"hostName\":\"").append(NetworkUtils.escapeJson(snap.hostName)).append("\",");
        sb.append("\"allowMembersToSend\":").append(snap.allowMembersToSend).append(',');
        sb.append("\"deviceCount\":").append(snap.totalDeviceCount()).append(',');
        sb.append("\"revision\":").append(snap.revision).append(',');
        sb.append("\"url\":\"").append(NetworkUtils.escapeJson(baseUrl == null ? "" : baseUrl)).append("\",");

        sb.append("\"members\":[");
        for (int i = 0; i < snap.members.size(); i++) {
            RoomMember m = snap.members.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
                .append("\"id\":\"").append(NetworkUtils.escapeJson(m.id)).append("\",")
                .append("\"name\":\"").append(NetworkUtils.escapeJson(m.name)).append("\",")
                .append("\"browser\":").append(m.isBrowser)
                .append('}');
        }
        sb.append("],");

        sb.append("\"files\":[");
        for (int i = 0; i < snap.files.size(); i++) {
            RoomFileOffer f = snap.files.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
                .append("\"id\":\"").append(NetworkUtils.escapeJson(f.id)).append("\",")
                .append("\"fileName\":\"").append(NetworkUtils.escapeJson(f.fileName)).append("\",")
                .append("\"mimeType\":\"").append(NetworkUtils.escapeJson(f.mimeType)).append("\",")
                .append("\"sizeBytes\":").append(f.sizeBytes).append(',')
                .append("\"sizeLabel\":\"").append(NetworkUtils.escapeJson(NetworkUtils.formatBytes(f.sizeBytes))).append("\",")
                .append("\"isImage\":").append(f.isImage()).append(',')
                .append("\"sourceLabel\":\"").append(NetworkUtils.escapeJson(f.senderName)).append("\",")
                .append("\"downloads\":").append(f.downloadCount)
                .append('}');
        }
        sb.append("],");

        sb.append("\"snippets\":[");
        for (int i = 0; i < snap.snippets.size(); i++) {
            RoomSnippet s = snap.snippets.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
                .append("\"id\":\"").append(NetworkUtils.escapeJson(s.id)).append("\",")
                .append("\"text\":\"").append(NetworkUtils.escapeJson(s.text)).append("\",")
                .append("\"sender\":\"").append(NetworkUtils.escapeJson(s.sender)).append("\",")
                .append("\"time\":\"").append(NetworkUtils.escapeJson(timeFmt.format(new Date(s.timestampMs)))).append("\"")
                .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private void notifyChanged() {
        revision.incrementAndGet();
        RoomSnapshot snap = snapshot();
        for (SessionListener listener : listeners) {
            try {
                listener.onSessionChanged(snap);
            } catch (Throwable ignored) {
                // Keep listener dispatch resilient
            }
        }
    }
}
