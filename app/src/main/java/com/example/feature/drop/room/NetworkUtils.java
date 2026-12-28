package com.example.feature.drop.room;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * Low-level LAN/Hotspot networking and formatting utilities for the offline Group Room engine.
 * Zero external dependencies and zero internet calls.
 */
public final class NetworkUtils {

    private static final String ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String[] BLOCKED_PREFIXES = {
        "rmnet", "v4-", "clat", "ccmni", "tun", "tap", "ppp",
        "pdp", "wwan", "seth", "epdg", "ims", "dummy", "radio", "lo"
    };

    private NetworkUtils() {
    }

    /**
     * Generates a human-friendly 6-character uppercase room code (excluding ambiguous 0/O/1/I).
     */
    public static String generateRoomCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            int idx = RANDOM.nextInt(ROOM_CODE_ALPHABET.length());
            sb.append(ROOM_CODE_ALPHABET.charAt(idx));
        }
        return sb.toString();
    }

    /**
     * Detects the most appropriate local IPv4 address for hosting a temporary LAN/Hotspot room.
     * Strictly ignores loopback, link-local, cellular, and VPN tunnel interfaces.
     */
    public static String detectLocalHostIpv4() {
        List<CandidateIp> candidates = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) {
                return null;
            }
            for (NetworkInterface nif : Collections.list(interfaces)) {
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                String name = nif.getName() == null ? "" : nif.getName().toLowerCase(Locale.US);
                if (isBlockedInterface(name) || !isAllowedLanInterface(name)) {
                    continue;
                }
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress() || addr.isLinkLocalAddress()) {
                        continue;
                    }
                    String ip = addr.getHostAddress();
                    if (ip == null || !isPrivateLanIpv4(ip)) {
                        continue;
                    }
                    int priority = scoreInterface(name, ip);
                    candidates.add(new CandidateIp(priority, ip));
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        if (candidates.isEmpty()) {
            return null;
        }
        Collections.sort(candidates, (a, b) -> Integer.compare(a.priority, b.priority));
        return candidates.get(0).ip;
    }

    private static int scoreInterface(String name, String ip) {
        boolean isAp = name.startsWith("ap")
            || name.startsWith("swlan")
            || name.startsWith("softap")
            || name.startsWith("tether")
            || name.startsWith("p2p")
            || "wlan1".equals(name)
            || "wlan2".equals(name);
        if (isAp && ip.startsWith("192.168.")) {
            return ip.endsWith(".1") ? 1 : 2;
        }
        if ("wlan0".equals(name) && ip.startsWith("192.168.")) {
            return 3;
        }
        if (name.startsWith("wlan") && !ip.startsWith("172.")) {
            return 4;
        }
        if (isAp) {
            return 5;
        }
        if (name.startsWith("eth") || name.startsWith("rndis") || name.startsWith("usb")) {
            return 6;
        }
        return 10;
    }

    private static boolean isBlockedInterface(String nameLower) {
        for (String prefix : BLOCKED_PREFIXES) {
            if (nameLower.startsWith(prefix)) {
                return true;
            }
        }
        return nameLower.contains("rmnet") || nameLower.contains("ccmni");
    }

    private static boolean isAllowedLanInterface(String nameLower) {
        return nameLower.startsWith("wlan")
            || nameLower.startsWith("ap")
            || nameLower.startsWith("swlan")
            || nameLower.startsWith("softap")
            || nameLower.startsWith("p2p")
            || nameLower.startsWith("eth")
            || nameLower.startsWith("rndis")
            || nameLower.startsWith("usb")
            || nameLower.startsWith("br")
            || nameLower.startsWith("tether");
    }

    private static boolean isPrivateLanIpv4(String ip) {
        if (ip.startsWith("192.168.") || ip.startsWith("10.")) {
            return true;
        }
        if (ip.startsWith("172.")) {
            int dot = ip.indexOf('.', 4);
            if (dot > 4) {
                try {
                    int second = Integer.parseInt(ip.substring(4, dot));
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    public static String buildBaseUrl(String hostIp, int port) {
        if (hostIp == null || hostIp.trim().isEmpty()) {
            return null;
        }
        return "http://" + hostIp.trim() + ":" + port;
    }

    /**
     * Builds a safe normalized HTTP URL from a user-entered IP or IP:port or full URL.
     */
    public static String normalizeRoomTargetUrl(String rawInput, int defaultPort) {
        if (rawInput == null) {
            return null;
        }
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.regionMatches(true, 0, "akit://", 0, 7)) {
            int qIdx = trimmed.indexOf("url=");
            if (qIdx >= 0) {
                String tail = trimmed.substring(qIdx + 4);
                int amp = tail.indexOf('&');
                if (amp >= 0) {
                    tail = tail.substring(0, amp);
                }
                try {
                    trimmed = java.net.URLDecoder.decode(tail, "UTF-8");
                } catch (Exception ignored) {
                    trimmed = tail;
                }
            }
        }
        String withoutScheme = trimmed;
        if (withoutScheme.regionMatches(true, 0, "http://", 0, 7)) {
            withoutScheme = withoutScheme.substring(7);
        } else if (withoutScheme.regionMatches(true, 0, "https://", 0, 8)) {
            withoutScheme = withoutScheme.substring(8);
        }
        int slash = withoutScheme.indexOf('/');
        if (slash >= 0) {
            withoutScheme = withoutScheme.substring(0, slash);
        }
        if (withoutScheme.isEmpty()) {
            return null;
        }
        int colon = withoutScheme.lastIndexOf(':');
        if (colon > 0 && colon < withoutScheme.length() - 1) {
            String host = withoutScheme.substring(0, colon).trim();
            String portStr = withoutScheme.substring(colon + 1).trim();
            try {
                int parsedPort = Integer.parseInt(portStr);
                if (!host.isEmpty() && parsedPort > 0 && parsedPort <= 65535) {
                    return "http://" + host + ":" + parsedPort;
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return "http://" + withoutScheme + ":" + defaultPort;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0L) {
            return "0 B";
        }
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    public static String formatSpeed(double bytesPerSec) {
        if (bytesPerSec <= 0.0 || !Double.isFinite(bytesPerSec)) {
            return "—";
        }
        double mb = bytesPerSec / (1024.0 * 1024.0);
        if (mb >= 1.0) {
            return String.format(Locale.US, "%.1f MB/s", mb);
        }
        return String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0);
    }

    public static String sanitizeFileName(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "RoomFile_" + System.currentTimeMillis() + ".bin";
        }
        String s = raw.replace('\\', '/');
        int lastSlash = s.lastIndexOf('/');
        if (lastSlash >= 0) {
            s = s.substring(lastSlash + 1);
        }
        s = s.replace("..", "")
            .replaceAll("[\\r\\n\\t\"<>|:*?]", "_")
            .trim();
        return s.isEmpty() ? "RoomFile_" + System.currentTimeMillis() + ".bin" : s;
    }

    public static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    public static String guessMimeType(String fileName, String fallback) {
        if (fallback != null && !fallback.trim().isEmpty()
            && !"application/octet-stream".equalsIgnoreCase(fallback.trim())) {
            return fallback.trim();
        }
        if (fileName == null) {
            return "application/octet-stream";
        }
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (lower.endsWith(".txt") || lower.endsWith(".log") || lower.endsWith(".md")) return "text/plain";
        if (lower.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    private static final class CandidateIp {
        final int priority;
        final String ip;

        CandidateIp(int priority, String ip) {
            this.priority = priority;
            this.ip = ip;
        }
    }
}
