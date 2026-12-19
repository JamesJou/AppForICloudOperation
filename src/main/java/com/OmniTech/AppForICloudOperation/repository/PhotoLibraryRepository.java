package com.OmniTech.AppForICloudOperation.repository;

import com.OmniTech.AppForICloudOperation.model.PhotoItem;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface PhotoLibraryRepository {

    Path getFolder();

    Path getUploadFolder();

    boolean exists();

    /* All photos and videos, newest first. */
    List<PhotoItem> findAll();

    /* The file of a photo, if the id names a photo inside the library. */
    Optional<Path> findFile(String id);

    boolean delete(String id) throws IOException;

    PhotoItem save(String fileName, InputStream content) throws IOException;
}
