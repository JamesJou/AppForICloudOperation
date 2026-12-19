package com.OmniTech.AppForICloudOperation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.OmniTech.AppForICloudOperation.model.LibraryStatus;
import com.OmniTech.AppForICloudOperation.model.PhotoItem;
import com.OmniTech.AppForICloudOperation.model.PhotoPage;

// Runs the real server against a temporary folder standing in for the iCloud Photos folder.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PhotoLibraryApiTests {

    private static final Path LIBRARY;

    static {
        try {
            LIBRARY = Files.createTempDirectory("icloud-photos-test");
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void libraryFolder(DynamicPropertyRegistry registry) {
        registry.add("icloud.photos.folder", LIBRARY::toString);
    }

    @Value("${local.server.port}")
    private int port;

    private final RestTemplate restTemplate = new RestTemplate();

    private String url(String path) {
        return "http://localhost:" + port + "/api/library" + path;
    }

    // 25 photos, photo-00.jpg the oldest and photo-24.jpg the newest.
    @BeforeEach
    void fillLibrary() throws IOException {
        FileSystemUtils.deleteRecursively(LIBRARY);
        Files.createDirectories(LIBRARY.resolve("Photos"));
        for (int i = 0; i < 25; i++) {
            Path file = LIBRARY.resolve("Photos/photo-" + String.format("%02d", i) + ".jpg");
            Files.write(file, new byte[] {(byte) i});
            Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i * 60L)));
        }
    }

    @AfterAll
    static void removeLibrary() throws IOException {
        FileSystemUtils.deleteRecursively(LIBRARY);
    }

    private PhotoPage getPage(int offset, int limit) {
        return restTemplate.getForObject(url("/photos?offset=" + offset + "&limit=" + limit), PhotoPage.class);
    }

    @Test
    void statusShowsTheFolderAndCount() {
        LibraryStatus status = restTemplate.getForObject(url("/status"), LibraryStatus.class);

        assertTrue(status.connected());
        assertEquals(25, status.photoCount());
        assertEquals(LIBRARY.resolve("Photos").toString(), status.uploadFolder());
    }

    @Test
    void pagesThroughTheLibraryTenAtATime() {
        PhotoPage first = restTemplate.getForObject(url("/photos"), PhotoPage.class);
        assertEquals(25, first.total());
        assertEquals(10, first.items().size());
        assertEquals("photo-24.jpg", first.items().get(0).name());
        assertEquals("photo-15.jpg", first.items().get(9).name());

        PhotoPage second = getPage(10, 10);
        assertEquals("photo-14.jpg", second.items().get(0).name());

        PhotoPage last = getPage(20, 10);
        assertEquals(5, last.items().size());
        assertEquals("photo-00.jpg", last.items().get(4).name());

        assertTrue(getPage(30, 10).items().isEmpty());
    }

    @Test
    void servesThePhotoFile() {
        PhotoItem photo = getPage(0, 1).items().get(0);

        ResponseEntity<byte[]> response = restTemplate.getForEntity(
                url("/photos/" + photo.id() + "/content"), byte[].class);

        assertEquals(MediaType.IMAGE_JPEG, response.getHeaders().getContentType());
        assertArrayEquals(new byte[] {24}, response.getBody());
        assertTrue(response.getHeaders().getContentDisposition().isInline());
    }

    @Test
    void deletesAPhoto() {
        PhotoItem photo = getPage(0, 1).items().get(0);

        ResponseEntity<Void> response = restTemplate.exchange(
                url("/photos/" + photo.id()), HttpMethod.DELETE, null, Void.class);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        assertFalse(Files.exists(LIBRARY.resolve("Photos/photo-24.jpg")));
        assertEquals(24, getPage(0, 10).total());

        HttpClientErrorException again = assertThrows(HttpClientErrorException.class,
                () -> restTemplate.exchange(url("/photos/" + photo.id()), HttpMethod.DELETE, null, Void.class));
        assertEquals(HttpStatus.NOT_FOUND, again.getStatusCode());
    }

    @Test
    void uploadsPhotos() {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("files", namedFile("new-photo.png", new byte[] {7, 7}));
        form.add("files", namedFile("clip.mp4", new byte[] {8}));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        ResponseEntity<List<PhotoItem>> response = restTemplate.exchange(url("/photos"), HttpMethod.POST,
                new HttpEntity<>(form, headers), new ParameterizedTypeReference<List<PhotoItem>>() { });

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(2, response.getBody().size());
        assertTrue(Files.exists(LIBRARY.resolve("Photos/new-photo.png")));
        assertTrue(Files.exists(LIBRARY.resolve("Photos/clip.mp4")));
        assertEquals(27, getPage(0, 10).total());
    }

    @Test
    void rejectsUploadsThatAreNotPhotos() {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("files", namedFile("ok.jpg", new byte[] {1}));
        form.add("files", namedFile("script.exe", new byte[] {2}));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        HttpClientErrorException error = assertThrows(HttpClientErrorException.class,
                () -> restTemplate.exchange(url("/photos"), HttpMethod.POST,
                        new HttpEntity<>(form, headers), String.class));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertTrue(error.getResponseBodyAsString().contains("script.exe"), error.getResponseBodyAsString());
        // Nothing was saved, not even the valid file.
        assertFalse(Files.exists(LIBRARY.resolve("Photos/ok.jpg")));
    }

    @Test
    void unknownOrEscapingIdsAreNotFound() {
        HttpClientErrorException unknown = assertThrows(HttpClientErrorException.class,
                () -> restTemplate.getForEntity(url("/photos/bm9wZS5qcGc/content"), byte[].class));
        assertEquals(HttpStatus.NOT_FOUND, unknown.getStatusCode());

        // "../../windows/win.ini" encoded as an id
        HttpClientErrorException escape = assertThrows(HttpClientErrorException.class,
                () -> restTemplate.getForEntity(url("/photos/Li4vLi4vd2luZG93cy93aW4uaW5p/content"), byte[].class));
        assertEquals(HttpStatus.NOT_FOUND, escape.getStatusCode());
    }

    @Test
    void rejectsInvalidPaging() {
        for (String query : List.of("?limit=0", "?limit=101", "?offset=-1")) {
            HttpClientErrorException error = assertThrows(HttpClientErrorException.class,
                    () -> restTemplate.getForObject(url("/photos" + query), Map.class));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode(), query);
        }
    }

    private static ByteArrayResource namedFile(String name, byte[] content) {
        return new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return name;
            }
        };
    }
}
