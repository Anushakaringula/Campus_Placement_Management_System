package com.iiitbasar.placement.config;

import com.iiitbasar.placement.storage.StoredFiles;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes files that are not in use any more. Tests switch the whole class off, because a test
 * must never work through the list of another database.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty("app.storage.cleanup.enabled")
public class FileCleanupWorker {

    private final StoredFiles storedFiles;

    public FileCleanupWorker(StoredFiles storedFiles) {
        this.storedFiles = storedFiles;
    }

    @Scheduled(
        initialDelayString = "${app.storage.cleanup.delay-ms}",
        fixedDelayString = "${app.storage.cleanup.delay-ms}"
    )
    public void deleteDue() {
        storedFiles.deleteDue();
    }
}
