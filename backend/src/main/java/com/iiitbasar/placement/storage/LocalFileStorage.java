package com.iiitbasar.placement.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * Keeps files in a folder on this computer. The folder is not served by the web server, so the
 * only way to a file is through a controller that checks the user.
 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local")
public class LocalFileStorage implements FileStorage {

    private final Path root;

    public LocalFileStorage(@Value("${app.storage.local-directory}") Path directory) {
        this.root = directory.toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, byte[] content) throws IOException {

        Path target = resolve(key);
        Files.createDirectories(target.getParent());

        // Written under another name first, so nobody can ever read half a file.
        // createTempFile() lets only the current system user read it.
        Path partial = Files.createTempFile(target.getParent(), "upload-", ".tmp");

        try {
            Files.write(partial, content, StandardOpenOption.SYNC);
            Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(resolve(key));
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(resolve(key));
    }

    /** Two checks against leaving the folder. Keys are random, so neither should ever fail. */
    private Path resolve(String key) {

        Path path = root.resolve(StorageKeys.check(key)).normalize();

        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Storage key leaves the storage folder");
        }

        return path;
    }
}
