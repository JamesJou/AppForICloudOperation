package com.OmniTech.AppForICloudOperation.repository.util;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/*
 * The file types treated as photos and videos, by file extension.
 */
public final class MediaTypes {

    private static final Map<String, String> CONTENT_TYPES = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("bmp", "image/bmp"),
            Map.entry("tif", "image/tiff"),
            Map.entry("tiff", "image/tiff"),
            Map.entry("heic", "image/heic"),
            Map.entry("heif", "image/heif"),
            Map.entry("dng", "image/x-adobe-dng"),
            Map.entry("mov", "video/quicktime"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("m4v", "video/x-m4v"));

    // Types most web browsers can display.
    private static final Set<String> PREVIEWABLE = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "mp4", "m4v", "mov");

    private MediaTypes() {
    }

    public static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static boolean isMedia(String fileName) {
        return CONTENT_TYPES.containsKey(extension(fileName));
    }

    public static String contentType(String fileName) {
        return CONTENT_TYPES.getOrDefault(extension(fileName), "application/octet-stream");
    }

    public static boolean isVideo(String fileName) {
        return contentType(fileName).startsWith("video/");
    }

    public static boolean isPreviewable(String fileName) {
        return PREVIEWABLE.contains(extension(fileName));
    }
}
