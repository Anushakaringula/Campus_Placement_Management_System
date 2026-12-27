package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CsvFile;
import com.iiitbasar.placement.dto.ImportPreview;
import com.iiitbasar.placement.enums.ImportRowStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What both CSV imports share. An import has two requests, and each one gets the file. The preview saves
 * nothing, not even the file. The confirmation checks everything again and compares the outcome with the
 * preview by its fingerprint, so nobody can confirm one thing and get another.
 */
final class ImportFiles {

    private static final int MAXIMUM_BYTES = 1024 * 1024;

    private ImportFiles() {
    }

    static byte[] read(MultipartFile file) {

        if (file.getSize() > MAXIMUM_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file must be 1 MB or smaller");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @param state what the outcome depends on besides the rows, such as the versions of saved results */
    static ImportPreview preview(byte[] content, List<ImportPreview.Row> rows, String state) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(content);
            rows.forEach(row -> digest.update(
                (row.row() + " " + row.status() + " " + row.note() + "\n").getBytes(StandardCharsets.UTF_8)));
            digest.update(state.getBytes(StandardCharsets.UTF_8));
            return ImportPreview.of(HexFormat.of().formatHex(digest.digest()), rows);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    static void requireSame(ImportPreview preview, String fingerprint) {
        if (!preview.fingerprint().equals(fingerprint)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Nothing was saved. The file or the saved records changed after the preview. Check the new preview");
        }
    }

    /** The rows that would not be saved, with the reasons. It can be corrected and uploaded again. */
    static CsvFile problems(String fileName, List<String> columns, ImportPreview preview) {

        return new CsvFile(fileName, Csv.write(printer -> {
            Csv.row(printer, Stream.concat(
                columns.stream(), Stream.of(Csv.ROW_COLUMN, Csv.PROBLEMS_COLUMN)).toArray());
            for (ImportPreview.Row row : preview.rows()) {
                if (row.status() == ImportRowStatus.INVALID || row.status() == ImportRowStatus.DUPLICATE) {
                    List<Object> cells = new ArrayList<>(columns.stream().map(row.values()::get).toList());
                    cells.add(row.row());
                    cells.add(String.join(". ", row.problems()));
                    Csv.row(printer, cells.toArray());
                }
            }
        }));
    }

    /** In which rows each key is. Empty keys are left out. */
    static Map<String, List<Integer>> rowsBy(Csv.Table table, Function<Csv.Line, String> key) {
        Map<String, List<Integer>> rows = new HashMap<>();
        for (Csv.Line line : table.lines()) {
            if (!key.apply(line).isEmpty()) {
                rows.computeIfAbsent(key.apply(line), ignored -> new ArrayList<>()).add(line.row());
            }
        }
        return rows;
    }

    /** Every copy is refused, because nobody can know which one is right. */
    static void addRepeated(List<String> problems, String what, List<Integer> rows, int own) {
        if (rows != null && rows.size() > 1) {
            problems.add(what + " is also in row " + rows.stream()
                .filter(row -> row != own).limit(5).map(String::valueOf).collect(Collectors.joining(", ")));
        }
    }
}
