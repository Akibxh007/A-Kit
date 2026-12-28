package com.example.feature.update;

/**
 * Pure Java semantic version normalizer and comparator used by the offline-safe In-App Updater.
 */
public final class SemanticVersionComparator {

    private SemanticVersionComparator() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return "0";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1).trim();
        }
        int dash = trimmed.indexOf('-');
        if (dash >= 0) {
            trimmed = trimmed.substring(0, dash);
        }
        int plus = trimmed.indexOf('+');
        if (plus >= 0) {
            trimmed = trimmed.substring(0, plus);
        }
        return trimmed.isEmpty() ? "0" : trimmed;
    }

    public static boolean isRemoteNewer(String remoteVersion, String localVersion) {
        int[] remoteParts = parseParts(normalize(remoteVersion));
        int[] localParts = parseParts(normalize(localVersion));
        int maxLen = Math.max(remoteParts.length, localParts.length);
        for (int i = 0; i < maxLen; i++) {
            int r = i < remoteParts.length ? remoteParts[i] : 0;
            int l = i < localParts.length ? localParts[i] : 0;
            if (r > l) {
                return true;
            }
            if (r < l) {
                return false;
            }
        }
        return false;
    }

    private static int[] parseParts(String version) {
        String[] tokens = version.split("\\.");
        int[] parts = new int[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            try {
                parts[i] = Integer.parseInt(tokens[i].trim());
            } catch (NumberFormatException ignored) {
                parts[i] = 0;
            }
        }
        return parts;
    }
}
