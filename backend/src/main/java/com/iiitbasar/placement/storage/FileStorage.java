package com.iiitbasar.placement.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Where uploaded files are kept. The rest of the application knows only this interface, so local
 * files can be replaced by cloud object storage with one new class and no other change.
 *
 * A key is made by StoredFiles, never from anything a user typed. A file is never changed after it
 * is stored: a new version gets a new key.
 */
public interface FileStorage {

    /** Saves the whole file or nothing. */
    void store(String key, byte[] content) throws IOException;

    /** The caller closes the stream. Throws NoSuchFileException if there is no such file. */
    InputStream open(String key) throws IOException;

    /** Deleting a file that does not exist is not an error, so it can be repeated safely. */
    void delete(String key) throws IOException;
}
