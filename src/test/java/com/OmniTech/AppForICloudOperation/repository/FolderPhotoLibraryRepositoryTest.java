package com.OmniTech.AppForICloudOperation.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.OmniTech.AppForICloudOperation.model.PhotoItem;

class FolderPhotoLibraryRepositoryTest {

    @TempDir
    Path folder;

    private Path createFile(String relativePath, int minutesAgo) throws Exception {
        Path file = folder.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "data of " + relativePath);
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minusSeconds(minutesAgo * 60L)));
        return file;
    }

    private FolderPhotoLibraryRepository repository() {
        return new FolderPhotoLibraryRepository(folder.toString(), "");
    }

    @Test
    void listsOnlyPhotosAndVideosNewestFirst() throws Exception {
        createFile("Photos/old.jpg", 30);
        createFile("Photos/newest.HEIC", 1);
        createFile("Photos/clip.mov", 10);
        createFile("Photos/notes.txt", 5);          // not a photo
        createFile("Photos/desktop.ini", 5);        // not a photo
        createFile(".thumbnails/hidden.jpg", 2);    // hidden folder

        List<PhotoItem> items = repository().findAll();

        assertEquals(List.of("newest.HEIC", "clip.mov", "old.jpg"), items.stream().map(PhotoItem::name).toList());
        assertEquals("Photos", items.get(0).folder());
        assertEquals("image/heic", items.get(0).contentType());
        assertFalse(items.get(0).previewable());
        assertEquals("video", items.get(1).kind());
        assertTrue(items.get(2).previewable());
    }

    @Test
    void missingFolderGivesEmptyLibrary() {
        FolderPhotoLibraryRepository repository =
                new FolderPhotoLibraryRepository(folder.resolve("does-not-exist").toString(), "");

        assertFalse(repository.exists());
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void findsFileByIdAndRejectsPathsOutsideTheFolder() throws Exception {
        // The library is the "library" subfolder; secret.jpg sits next to it, outside the library.
        Path photo = createFile("library/Photos/a.jpg", 1);
        createFile("secret.jpg", 1);
        FolderPhotoLibraryRepository repository =
                new FolderPhotoLibraryRepository(folder.resolve("library").toString(), "");

        String id = repository.findAll().get(0).id();
        assertEquals(photo, repository.findFile(id).orElseThrow());

        String escape = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "../secret.jpg".getBytes(StandardCharsets.UTF_8));
        assertTrue(repository.findFile(escape).isEmpty());
        assertTrue(repository.findFile("not base64 !!").isEmpty());
        assertTrue(repository.findFile("").isEmpty());
    }

    @Test
    void deletesAPhoto() throws Exception {
        Path photo = createFile("Photos/a.jpg", 1);
        FolderPhotoLibraryRepository repository = repository();
        String id = repository.findAll().get(0).id();

        assertTrue(repository.delete(id));
        assertFalse(Files.exists(photo));
        assertFalse(repository.delete(id));
    }

    @Test
    void savesIntoPhotosSubfolderWithoutOverwriting() throws Exception {
        createFile("Photos/IMG_1.JPG", 1);
        FolderPhotoLibraryRepository repository = repository();

        assertEquals(folder.resolve("Photos"), repository.getUploadFolder());

        PhotoItem first = repository.save("IMG_1.JPG", new ByteArrayInputStream(new byte[] {1, 2, 3}));
        PhotoItem second = repository.save("C:\\Users\\me\\IMG_1.JPG", new ByteArrayInputStream(new byte[] {4}));

        assertEquals("IMG_1 (1).JPG", first.name());
        assertEquals("IMG_1 (2).JPG", second.name());
        assertEquals(3, first.sizeBytes());
        assertEquals("data of Photos/IMG_1.JPG", Files.readString(folder.resolve("Photos/IMG_1.JPG")));
        assertEquals(3, repository.findAll().size());
    }

    @Test
    void savesIntoUploadsFolderForOlderICloudVersions() throws Exception {
        Files.createDirectories(folder.resolve("Uploads"));
        Files.createDirectories(folder.resolve("Downloads"));

        assertEquals(folder.resolve("Uploads"), repository().getUploadFolder());
    }

    @Test
    void rejectsFilesThatAreNotPhotos() {
        FolderPhotoLibraryRepository repository = repository();

        assertThrows(IllegalArgumentException.class,
                () -> repository.save("virus.exe", new ByteArrayInputStream(new byte[0])));
        assertThrows(IllegalArgumentException.class,
                () -> repository.save(".jpg", new ByteArrayInputStream(new byte[0])));
    }
}
