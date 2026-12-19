package com.OmniTech.AppForICloudOperation.model;

/*
 * Whether the iCloud Photos folder was found, where it is expected,
 * and how many photos and videos are in it.
 */
public record LibraryStatus(String folder, boolean connected, int photoCount, String uploadFolder) {
}
