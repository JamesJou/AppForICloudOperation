package com.OmniTech.AppForICloudOperation.repository;

import com.OmniTech.AppForICloudOperation.model.PhotoItem;
import com.OmniTech.AppForICloudOperation.repository.util.MediaTypes;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/*
 * The photo library is the folder that iCloud for Windows keeps in sync with iCloud Photos.
 * Files deleted here are deleted from iCloud, and files saved here are uploaded,
 * once iCloud for Windows syncs.
 */
@Repository("photoLibraryRepository")
public class FolderPhotoLibraryRepository implements PhotoLibraryRepository {

    private final Path folder;
    private final String uploadFolderSetting;

    public FolderPhotoLibraryRepository(
            @Value("${icloud.photos.folder}") String folder,
            @Value("${icloud.photos.upload-folder:}") String uploadFolder) {
        this.folder = Paths.get(folder).toAbsolutePath().normalize();
        this.uploadFolderSetting = uploadFolder == null ? "" : uploadFolder.trim();
    }

    @Override
    public Path getFolder() {
        return folder;
    }

    /*
     * The configured upload folder, or else: "Photos" (newer iCloud for Windows),
     * "Uploads" (older versions), or the library folder itself.
     */
    @Override
    public Path getUploadFolder() {
        if (!uploadFolderSetting.isEmpty()) {
            return Paths.get(uploadFolderSetting).toAbsolutePath().normalize();
        }
        for (String name : List.of("Photos", "Uploads")) {
            Path candidate = folder.resolve(name);
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        return folder;
    }

    @Override
    public boolean exists() {
        return Files.isDirectory(folder);
    }

    @Override
    public List<PhotoItem> findAll() {
        if (!exists()) {
            return List.of();
        }
        List<PhotoItem> items = new ArrayList<>();
        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    // Skip hidden folders such as .thumbnails.
                    return !dir.equals(folder) && dir.getFileName().toString().startsWith(".")
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String name = file.getFileName().toString();
                    if (attrs.isRegularFile() && !name.startsWith(".") && MediaTypes.isMedia(name)) {
                        items.add(toItem(file, attrs));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    // A file or folder that cannot be read is left out rather than failing the whole list.
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        catch (IOException e) {
            throw new RuntimeException("Could not read the iCloud Photos folder " + folder, e);
        }

        items.sort(Comparator.comparing(PhotoItem::lastModified).reversed()
                .thenComparing(PhotoItem::name, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    @Override
    public Optional<Path> findFile(String id) {
        Path file = resolveId(id);
        if (file == null || !Files.isRegularFile(file) || !MediaTypes.isMedia(file.getFileName().toString())) {
            return Optional.empty();
        }
        return Optional.of(file);
    }

    @Override
    public boolean delete(String id) throws IOException {
        Optional<Path> file = findFile(id);
        if (file.isEmpty()) {
            return false;
        }
        Files.delete(file.get());
        return true;
    }

    /*
     * Saves a new photo in the upload folder. An existing file is never
     * overwritten: "IMG_1.JPG" becomes "IMG_1 (1).JPG", and so on.
     */
    @Override
    public PhotoItem save(String fileName, InputStream content) throws IOException {
        String name = safeFileName(fileName);
        if (!MediaTypes.isMedia(name)) {
            throw new IllegalArgumentException("Not a photo or video file type: " + name);
        }

        Path uploadFolder = getUploadFolder();
        Files.createDirectories(uploadFolder);

        int dot = name.lastIndexOf('.');
        String base = name.substring(0, dot);
        String extension = name.substring(dot);
        for (int n = 0; n < 10_000; n++) {
            Path target = uploadFolder.resolve(n == 0 ? name : base + " (" + n + ")" + extension);
            try {
                // CREATE_NEW semantics: fails if another file took the name in the meantime.
                Files.copy(content, target);
                return toItem(target, Files.readAttributes(target, BasicFileAttributes.class));
            }
            catch (FileAlreadyExistsException e) {
                // try the next name
            }
        }
        throw new IOException("Could not find a free file name for " + name);
    }

    // ---------- helpers ----------

    private PhotoItem toItem(Path file, BasicFileAttributes attrs) {
        String name = file.getFileName().toString();
        Path parent = folder.relativize(file).getParent();
        return new PhotoItem(
                toId(file),
                name,
                parent == null ? "" : parent.toString().replace('\\', '/'),
                attrs.size(),
                LocalDateTime.ofInstant(attrs.lastModifiedTime().toInstant(), ZoneId.systemDefault()),
                MediaTypes.isVideo(name) ? "video" : "image",
                MediaTypes.contentType(name),
                MediaTypes.isPreviewable(name));
    }

    /* The id is the file's path inside the library folder, Base64-encoded so it is safe in a URL. */
    private String toId(Path file) {
        Path relative = isInside(file) ? folder.relativize(file) : file.getFileName();
        String path = relative.toString().replace('\\', '/');
        return Base64.getUrlEncoder().withoutPadding().encodeToString(path.getBytes(StandardCharsets.UTF_8));
    }

    /* Turns an id back into a path; null if it is malformed or points outside the library folder. */
    private Path resolveId(String id) {
        try {
            String path = new String(Base64.getUrlDecoder().decode(id), StandardCharsets.UTF_8);
            Path file = folder.resolve(path).normalize();
            return isInside(file) ? file : null;
        }
        catch (IllegalArgumentException e) {
            // Not valid Base64, or not a valid path (InvalidPathException is an IllegalArgumentException).
            return null;
        }
    }

    private boolean isInside(Path file) {
        return file.startsWith(folder) && !file.equals(folder);
    }

    /* Keeps only the last part of an uploaded file's name, without characters Windows rejects. */
    private static String safeFileName(String fileName) {
        if (fileName == null) {
            throw new IllegalArgumentException("The file has no name.");
        }
        String name = fileName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[<>:\"|?*\\x00-\\x1F]", "_").trim();
        if (name.isEmpty() || name.startsWith(".") || name.lastIndexOf('.') <= 0) {
            throw new IllegalArgumentException("Not a valid file name: " + fileName);
        }
        return name;
    }
}
