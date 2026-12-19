package com.OmniTech.AppForICloudOperation.controller;

import com.OmniTech.AppForICloudOperation.model.LibraryStatus;
import com.OmniTech.AppForICloudOperation.model.PhotoItem;
import com.OmniTech.AppForICloudOperation.model.PhotoPage;
import com.OmniTech.AppForICloudOperation.repository.util.MediaTypes;
import com.OmniTech.AppForICloudOperation.service.PhotoLibraryService;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/library")
public class PhotoLibraryController {

    static final int DEFAULT_LIMIT = 10;
    static final int MAX_LIMIT = 100;

    private final PhotoLibraryService photoLibraryService;

    public PhotoLibraryController(PhotoLibraryService photoLibraryService) {
        this.photoLibraryService = photoLibraryService;
    }

    /* Whether the iCloud Photos folder was found, and how many photos it has. */
    @GetMapping("/status")
    public LibraryStatus getStatus() {
        return photoLibraryService.getStatus();
    }

    /*
     * One page of photos, newest first: /api/library/photos?offset=10&limit=10 gives photos 11 to 20.
     */
    @GetMapping("/photos")
    public PhotoPage getPhotos(
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "" + DEFAULT_LIMIT) int limit) {

        if (offset < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "offset must be 0 or more.");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + MAX_LIMIT + ".");
        }
        requireLibrary();
        return photoLibraryService.getPage(offset, limit);
    }

    /*
     * The photo or video file itself. Add ?download=true to save it instead of showing it.
     */
    @GetMapping("/photos/{id}/content")
    public ResponseEntity<Resource> getContent(@PathVariable String id,
                                               @RequestParam(defaultValue = "false") boolean download) {
        Path file = photoLibraryService.findFile(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such photo."));
        String name = file.getFileName().toString();

        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(name, StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(MediaTypes.contentType(name)))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(new FileSystemResource(file));
    }

    /* Deletes a photo; iCloud for Windows then deletes it from iCloud. 204, or 404 if there is no such photo. */
    @DeleteMapping("/photos/{id}")
    public ResponseEntity<Void> deletePhoto(@PathVariable String id) throws IOException {
        if (!photoLibraryService.delete(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such photo.");
        }
        return ResponseEntity.noContent().build();
    }

    /* Adds photos (form field "files"); iCloud for Windows then uploads them to iCloud. */
    @PostMapping("/photos")
    public ResponseEntity<List<PhotoItem>> uploadPhotos(@RequestParam("files") List<MultipartFile> files) throws IOException {
        requireLibrary();
        if (files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one file.");
        }
        for (MultipartFile file : files) {
            String name = file.getOriginalFilename();
            if (name == null || !MediaTypes.isMedia(name)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Not a photo or video: " + name + ". Nothing was uploaded.");
            }
        }

        List<PhotoItem> saved = new ArrayList<>();
        for (MultipartFile file : files) {
            try (InputStream in = file.getInputStream()) {
                saved.add(photoLibraryService.upload(file.getOriginalFilename(), in));
            }
            catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    private void requireLibrary() {
        if (!photoLibraryService.isConnected()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The iCloud Photos folder was not found. Set up iCloud for Windows first.");
        }
    }
}
