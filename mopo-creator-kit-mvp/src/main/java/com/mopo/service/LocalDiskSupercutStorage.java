package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Path;

/**
 * Local-disk {@link SupercutStoragePort}: the pre-existing behaviour,
 * kept verbatim — FFmpeg output under {@code <tmp>/mopo-supercuts/},
 * yt-dlp staging under {@code <tmp>/mopo-downloads/}. Directories are
 * created on construction, as before. See the port interface for why
 * this is the default and what replaces it (S3/R2, decision open).
 */
@Service
public class LocalDiskSupercutStorage implements SupercutStoragePort {

    private static final Logger log = LoggerFactory.getLogger(LocalDiskSupercutStorage.class);

    private final Path renderedVideoDirectory;
    private final Path downloadDirectory;

    public LocalDiskSupercutStorage() {
        String tmp = System.getProperty("java.io.tmpdir");
        this.renderedVideoDirectory = Path.of(tmp, "mopo-supercuts");
        this.downloadDirectory = Path.of(tmp, "mopo-downloads");
        ensureExists(renderedVideoDirectory);
        ensureExists(downloadDirectory);
    }

    private static void ensureExists(Path dir) {
        File file = dir.toFile();
        if (!file.exists() && !file.mkdirs()) {
            log.warn("Could not create supercut storage directory: {}", dir);
        }
    }

    @Override
    public Path renderedVideoDirectory() {
        return renderedVideoDirectory;
    }

    @Override
    public Path downloadDirectory() {
        return downloadDirectory;
    }
}
