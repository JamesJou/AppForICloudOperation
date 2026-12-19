package com.OmniTech.AppForICloudOperation.model;

import java.time.LocalDateTime;

/*
 * One photo or video in the iCloud Photos folder.
 *
 * id           identifies the file in API URLs (an encoded form of its path inside the folder)
 * name         the file name, e.g. IMG_1234.JPG
 * folder       the subfolder it is in, relative to the iCloud Photos folder ("" for the folder itself)
 * kind         "image" or "video"
 * contentType  e.g. image/jpeg
 * previewable  true when web browsers can show it (HEIC photos, for example, mostly cannot)
 */
public record PhotoItem(
        String id,
        String name,
        String folder,
        long sizeBytes,
        LocalDateTime lastModified,
        String kind,
        String contentType,
        boolean previewable) {
}
