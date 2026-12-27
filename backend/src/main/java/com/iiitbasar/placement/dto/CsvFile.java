package com.iiitbasar.placement.dto;

import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** A finished CSV file. */
public record CsvFile(
    String fileName,
    byte[] content
) {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    /** As an attachment, so a browser never shows it as a page. Spring Security forbids caching. */
    public ResponseEntity<byte[]> toResponse() {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header("Content-Disposition", ContentDisposition.attachment().filename(fileName).build().toString())
                .body(content);
    }
}
