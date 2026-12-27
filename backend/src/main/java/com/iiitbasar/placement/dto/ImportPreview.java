package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.ImportRowStatus;

import java.util.List;
import java.util.Map;

/**
 * What an import would do. Nothing is saved.
 *
 * @param fingerprint sent back with the confirmation. It shows whether the file and the outcome of every
 *                    row are still the ones in this preview. It is not a permission: everything is checked again.
 */
public record ImportPreview(
    String fingerprint,
    int valid,
    int unchanged,
    int duplicate,
    int invalid,
    List<Row> rows
) {

    /**
     * @param row    the row number as a spreadsheet shows it. The heading is row 1.
     * @param values the cells of the file by column
     * @param note   what a valid row replaces, or null
     */
    public record Row(
        int row, ImportRowStatus status, Map<String, String> values, List<String> problems, String note) {
    }

    public static ImportPreview of(String fingerprint, List<Row> rows) {
        return new ImportPreview(
            fingerprint,
            count(rows, ImportRowStatus.VALID),
            count(rows, ImportRowStatus.UNCHANGED),
            count(rows, ImportRowStatus.DUPLICATE),
            count(rows, ImportRowStatus.INVALID),
            rows
        );
    }

    private static int count(List<Row> rows, ImportRowStatus status) {
        return (int) rows.stream().filter(row -> row.status() == status).count();
    }
}
