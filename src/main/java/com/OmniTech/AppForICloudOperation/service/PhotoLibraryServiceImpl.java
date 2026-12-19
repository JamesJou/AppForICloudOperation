package com.OmniTech.AppForICloudOperation.service;

import com.OmniTech.AppForICloudOperation.model.LibraryStatus;
import com.OmniTech.AppForICloudOperation.model.PhotoItem;
import com.OmniTech.AppForICloudOperation.model.PhotoPage;
import com.OmniTech.AppForICloudOperation.repository.PhotoLibraryRepository;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Service("photoLibraryService")
public class PhotoLibraryServiceImpl implements PhotoLibraryService {

    private final PhotoLibraryRepository photoLibraryRepository;

    public PhotoLibraryServiceImpl(PhotoLibraryRepository photoLibraryRepository) {
        this.photoLibraryRepository = photoLibraryRepository;
    }

    @Override
    public LibraryStatus getStatus() {
        boolean connected = photoLibraryRepository.exists();
        return new LibraryStatus(
                photoLibraryRepository.getFolder().toString(),
                connected,
                connected ? photoLibraryRepository.findAll().size() : 0,
                photoLibraryRepository.getUploadFolder().toString());
    }

    @Override
    public boolean isConnected() {
        return photoLibraryRepository.exists();
    }

    @Override
    public PhotoPage getPage(int offset, int limit) {
        List<PhotoItem> all = photoLibraryRepository.findAll();
        int from = Math.min(offset, all.size());
        int to = Math.min(from + limit, all.size());
        return new PhotoPage(List.copyOf(all.subList(from, to)), offset, limit, all.size());
    }

    @Override
    public Optional<Path> findFile(String id) {
        return photoLibraryRepository.findFile(id);
    }

    @Override
    public boolean delete(String id) throws IOException {
        return photoLibraryRepository.delete(id);
    }

    @Override
    public PhotoItem upload(String fileName, InputStream content) throws IOException {
        return photoLibraryRepository.save(fileName, content);
    }
}
