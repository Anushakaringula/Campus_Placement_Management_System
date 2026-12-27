package com.iiitbasar.placement.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageTest {

    private static final String KEY = "resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf";

    @TempDir
    private Path folder;

    @Test
    void storesReadsAndDeletes() throws IOException {
        LocalFileStorage storage = new LocalFileStorage(folder.resolve("new/folder"));
        storage.store(KEY, new byte[]{1, 2, 3});

        try (var content = storage.open(KEY)) {
            assertThat(content.readAllBytes()).containsExactly(1, 2, 3);
        }
        Path file = folder.resolve("new/folder").resolve(KEY);
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
        try (var files = Files.list(file.getParent())) {
            assertThat(files).as("no temporary file is left").hasSize(1);
        }

        storage.delete(KEY);
        storage.delete(KEY);
        assertThatThrownBy(() -> storage.open(KEY)).isInstanceOf(NoSuchFileException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../secret.pdf", "resumes/../../secret.pdf", "/etc/passwd", "resumes/cv.pdf", "",
        "resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf/../../x", "resumes\\0f8fad5b-d9cb-469f-a165-70867728950e.pdf"
    })
    void refusesKeysThatItDidNotMake(String key) {
        LocalFileStorage storage = new LocalFileStorage(folder);
        assertThatThrownBy(() -> storage.open(key)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.store(key, new byte[1])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(IllegalArgumentException.class);
    }
}
