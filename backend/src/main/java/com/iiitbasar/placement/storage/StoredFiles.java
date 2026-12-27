package com.iiitbasar.placement.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Keeps the file storage and the database in step. A file cannot take part in a database
 * transaction, so every file that might have to go is first written down in
 * pending_file_deletions, and a background task deletes what is due.
 *
 * Upload: reserve() and commit, store the file, then keep() in the transaction that saves its
 * details. If anything fails or the application stops, the note stays and the file is deleted later.
 * Deletion: release() in the transaction that deletes the details. A rollback removes the note.
 */
@Service
public class StoredFiles {

    private static final Logger log = LoggerFactory.getLogger(StoredFiles.class);

    /** Much longer than any upload takes. */
    private static final Duration UPLOAD_TIME = Duration.ofHours(1);

    private static final Duration RETRY_DELAY = Duration.ofMinutes(10);

    private static final int MAX_PER_RUN = 100;

    private final JdbcTemplate jdbc;
    private final FileStorage storage;
    private final Clock clock;

    public StoredFiles(
            JdbcTemplate jdbc,
            FileStorage storage,
            Clock clock) {

        this.jdbc = jdbc;
        this.storage = storage;
        this.clock = clock;
    }

    /** A new key for a file that is about to be stored. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String reserve(String folder, String extension) {

        String key = folder + "/" + UUID.randomUUID() + "." + extension;

        deleteAfter(key, now().plus(UPLOAD_TIME));
        return key;
    }

    /** The file is in use now. Fails if the upload took so long that its file was given up. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void keep(String key) {

        if (jdbc.update(
                "DELETE FROM pending_file_deletions WHERE storage_key = ? AND delete_after > ?", key, now()) != 1) {
            throw new IllegalStateException("The upload took too long");
        }
    }

    /** The file is not in use any more. It is deleted after the commit. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(String key) {
        deleteAfter(key, now());
    }

    /** After a failed upload: do not wait for the whole upload time. Changes nothing for a file in use. */
    @Transactional
    public void giveUp(String key) {
        jdbc.update("UPDATE pending_file_deletions SET delete_after = ? WHERE storage_key = ?", now(), key);
    }

    /**
     * Called by a background task. No transaction is open while a file is deleted, because the storage can be
     * a slow network service. keep() refuses a file from the moment it is due, so none of these can come into
     * use again. If the application stops halfway, or two copies take the same file, it is deleted twice,
     * which is harmless.
     */
    public void deleteDue() {

        List<String> due = jdbc.queryForList(
            "SELECT storage_key FROM pending_file_deletions WHERE delete_after <= ? ORDER BY delete_after LIMIT ?",
            String.class, now(), MAX_PER_RUN);

        due.forEach(this::delete);
    }

    private void delete(String key) {
        try {
            storage.delete(key);
            jdbc.update("DELETE FROM pending_file_deletions WHERE storage_key = ?", key);
        } catch (IOException | RuntimeException e) {
            log.warn("File {} not deleted: {}. Trying again in {} minutes",
                key, e.getClass().getSimpleName(), RETRY_DELAY.toMinutes());
            jdbc.update("UPDATE pending_file_deletions SET delete_after = ? WHERE storage_key = ?",
                now().plus(RETRY_DELAY), key);
        }
    }

    private void deleteAfter(String key, LocalDateTime time) {
        jdbc.update("INSERT INTO pending_file_deletions (storage_key, delete_after) VALUES (?, ?)", key, time);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
