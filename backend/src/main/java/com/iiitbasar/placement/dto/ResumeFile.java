package com.iiitbasar.placement.dto;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** An open file. toResponse() sends it piece by piece, and Spring closes it. */
public record ResumeFile(
    String fileName,
    long sizeBytes,
    InputStream content
) {

    /**
     * Always as a PDF and as an attachment, whatever the file contains, so a browser never runs it as a
     * web page. Spring Security adds "nosniff" and forbids caching.
     */
    public ResponseEntity<InputStreamResource> toResponse() {

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(sizeBytes)
                .header("Content-Disposition", ContentDisposition.attachment()
                    .filename(fileName, StandardCharsets.UTF_8)
                    .build()
                    .toString())
                .body(new InputStreamResource(content));
    }
}
