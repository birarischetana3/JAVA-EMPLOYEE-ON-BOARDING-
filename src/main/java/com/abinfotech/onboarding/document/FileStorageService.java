package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.common.exception.InvalidFileException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Stores uploaded files on disk, outside the web root, under random names (UUID + extension).
 * The user's original file name is never used as a path, which blocks path-traversal tricks like "../../x".
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
    private static final Pattern STORED_NAME = Pattern.compile("^[0-9a-f-]{36}\\.(pdf|png|jpg|jpeg)$");

    private final Path root;

    public FileStorageService(@Value("${app.storage.upload-dir}") String uploadDir) {
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot create upload directory " + root, ex);
        }
        log.info("[FileStorageService] upload directory: {}", root);
    }

    /** Copies the stream to a new random file name and returns that name. */
    public String store(InputStream content, String extension) {
        String storedName = UUID.randomUUID() + "." + extension;
        Path target = resolveSafely(storedName);
        log.debug("[DEBUG][store] entry ext={} -> {}", extension, storedName);
        try (content) {
            Files.copy(content, target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to store file", ex);
        }
        log.debug("[DEBUG][store] exit bytes={}", sizeQuietly(target));
        return storedName;
    }

    public Resource load(String storedName) {
        Path p = resolveSafely(storedName);
        if (!Files.isRegularFile(p)) {
            throw new ResourceNotFoundException("Stored file", storedName);
        }
        return new FileSystemResource(p);
    }

    public void deleteQuietly(String storedName) {
        try {
            Files.deleteIfExists(resolveSafely(storedName));
        } catch (Exception ex) {
            log.warn("[deleteQuietly] could not delete {}: {}", storedName, ex.getMessage());
        }
    }

    /** Only names we generated are accepted, and the final path must stay inside the upload directory. */
    Path resolveSafely(String storedName) {
        if (storedName == null || !STORED_NAME.matcher(storedName).matches()) {
            throw new InvalidFileException("Invalid stored file name");
        }
        Path p = root.resolve(storedName).normalize();
        if (!p.startsWith(root)) {
            throw new InvalidFileException("Invalid file path");
        }
        return p;
    }

    private static long sizeQuietly(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return -1;
        }
    }
}
