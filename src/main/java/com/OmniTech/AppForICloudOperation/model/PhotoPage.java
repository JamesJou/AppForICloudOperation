package com.OmniTech.AppForICloudOperation.model;

import java.util.List;

/*
 * One page of the photo library: the photos from position offset,
 * at most limit of them, and the total number of photos in the library.
 */
public record PhotoPage(List<PhotoItem> items, int offset, int limit, int total) {
}
