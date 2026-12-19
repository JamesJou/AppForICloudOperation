package com.OmniTech.AppForICloudOperation.service;

import com.OmniTech.AppForICloudOperation.model.LibraryStatus;
import com.OmniTech.AppForICloudOperation.model.PhotoItem;
import com.OmniTech.AppForICloudOperation.model.PhotoPage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;

public interface PhotoLibraryService {

    LibraryStatus getStatus();

    /* Whether the iCloud Photos folder exists; quicker than getStatus(), which counts the photos. */
    boolean isConnected();

    PhotoPage getPage(int offset, int limit);

    Optional<Path> findFile(String id);

    boolean delete(String id) throws IOException;

    PhotoItem upload(String fileName, InputStream content) throws IOException;
}
