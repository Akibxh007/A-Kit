package com.example.feature.drop.http;

import android.webkit.MimeTypeMap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Offline MIME type resolver shared across Universal Drop, Group Room, and LAN HTTP streaming.
 * Uses a deterministic built-in map before falling back to Android's MimeTypeMap so APKs,
 * archives, modern image formats, and web assets always serve with accurate Content-Type headers.
 */
public final class MimeTypeResolver {

    private static final String DEFAULT_MIME = "application/octet-stream";
    private static final Map<String, String> EXTENSION_MAP;

    static {
        Map<String, String> map = new HashMap<>(64);
        // Web & code
        map.put("html", "text/html; charset=utf-8");
        map.put("htm", "text/html; charset=utf-8");
        map.put("css", "text/css; charset=utf-8");
        map.put("js", "application/javascript; charset=utf-8");
        map.put("mjs", "application/javascript; charset=utf-8");
        map.put("json", "application/json; charset=utf-8");
        map.put("xml", "application/xml; charset=utf-8");
        map.put("svg", "image/svg+xml");
        map.put("txt", "text/plain; charset=utf-8");
        map.put("md", "text/markdown; charset=utf-8");
        map.put("csv", "text/csv; charset=utf-8");
        map.put("log", "text/plain; charset=utf-8");
        map.put("kt", "text/plain; charset=utf-8");
        map.put("java", "text/plain; charset=utf-8");
        map.put("py", "text/plain; charset=utf-8");
        map.put("sh", "text/plain; charset=utf-8");

        // Images
        map.put("jpg", "image/jpeg");
        map.put("jpeg", "image/jpeg");
        map.put("png", "image/png");
        map.put("webp", "image/webp");
        map.put("gif", "image/gif");
        map.put("heic", "image/heic");
        map.put("heif", "image/heif");
        map.put("avif", "image/avif");
        map.put("bmp", "image/bmp");
        map.put("ico", "image/x-icon");

        // Video
        map.put("mp4", "video/mp4");
        map.put("m4v", "video/x-m4v");
        map.put("mkv", "video/x-matroska");
        map.put("webm", "video/webm");
        map.put("mov", "video/quicktime");
        map.put("avi", "video/x-msvideo");
        map.put("3gp", "video/3gpp");

        // Audio
        map.put("mp3", "audio/mpeg");
        map.put("m4a", "audio/mp4");
        map.put("aac", "audio/aac");
        map.put("flac", "audio/flac");
        map.put("wav", "audio/wav");
        map.put("ogg", "audio/ogg");
        map.put("opus", "audio/opus");

        // Android packages & archives
        map.put("apk", "application/vnd.android.package-archive");
        map.put("apks", "application/octet-stream");
        map.put("xapk", "application/octet-stream");
        map.put("zip", "application/zip");
        map.put("7z", "application/x-7z-compressed");
        map.put("rar", "application/vnd.rar");
        map.put("tar", "application/x-tar");
        map.put("gz", "application/gzip");
        map.put("bz2", "application/x-bzip2");
        map.put("xz", "application/x-xz");

        // Documents
        map.put("pdf", "application/pdf");
        map.put("doc", "application/msword");
        map.put("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        map.put("xls", "application/vnd.ms-excel");
        map.put("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        map.put("ppt", "application/vnd.ms-powerpoint");
        map.put("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");
        map.put("epub", "application/epub+zip");

        EXTENSION_MAP = Collections.unmodifiableMap(map);
    }

    private MimeTypeResolver() {
    }

    /**
     * Resolves the best MIME type for a filename, preferring a non-generic supplied hint.
     */
    public static String resolve(String fileName, String hint) {
        if (hint != null) {
            String trimmedHint = hint.trim();
            if (!trimmedHint.isEmpty() && !DEFAULT_MIME.equalsIgnoreCase(trimmedHint)) {
                return trimmedHint;
            }
        }
        String ext = extractExtension(fileName);
        if (ext != null) {
            String builtIn = EXTENSION_MAP.get(ext);
            if (builtIn != null) {
                return builtIn;
            }
            String platform = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (platform != null && !platform.trim().isEmpty()) {
                return platform;
            }
        }
        return DEFAULT_MIME;
    }

    public static String extractExtension(String fileName) {
        if (fileName == null) {
            return null;
        }
        int slash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        int dot = fileName.lastIndexOf('.');
        if (dot <= slash || dot >= fileName.length() - 1) {
            return null;
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.US);
    }

    public static boolean isImageMime(String mimeType) {
        return mimeType != null && mimeType.toLowerCase(Locale.US).startsWith("image/");
    }

    public static boolean isMediaMime(String mimeType) {
        if (mimeType == null) {
            return false;
        }
        String lower = mimeType.toLowerCase(Locale.US);
        return lower.startsWith("video/") || lower.startsWith("audio/");
    }
}
