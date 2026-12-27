package com.iiitbasar.placement.service;

import com.iiitbasar.placement.exception.InvalidFieldsException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes CSV files for spreadsheets and reads the ones that people upload. Commons CSV handles commas,
 * quotes and line breaks inside a cell in both directions.
 */
final class Csv {

    /** Tells Excel that the file is UTF-8. Without it, names with special letters look broken. */
    static final String BYTE_ORDER_MARK = "\uFEFF";

    private Csv() {
    }

    interface Content {
        void writeTo(CSVPrinter printer) throws IOException;
    }

    static byte[] write(Content content) {
        StringWriter text = new StringWriter().append(BYTE_ORDER_MARK);
        try (CSVPrinter printer = new CSVPrinter(text, CSVFormat.EXCEL)) {
            content.writeTo(printer);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    static void row(CSVPrinter printer, Object... values) throws IOException {
        printer.printRecord(Arrays.stream(values).map(Csv::safe).toArray());
    }

    /**
     * A spreadsheet runs a cell that starts with one of these characters as a formula. A student could
     * choose such a name and attack whoever opens the report. An apostrophe turns it into text.
     * Numbers and dates come from their own types and need nothing.
     */
    static Object safe(Object value) {
        if (!(value instanceof String text) || text.isEmpty()) {
            return value;
        }
        return isFormula(text) ? "'" + text : text;
    }

    private static boolean isFormula(String text) {
        String visible = text.stripLeading();
        return !text.isEmpty() && "\t\r\n".indexOf(text.charAt(0)) >= 0
                || !visible.isEmpty() && "=+-@".indexOf(visible.charAt(0)) >= 0;
    }


    // Reading

    /** Columns of our own error reports. A corrected report can be uploaded as it is. */
    static final String ROW_COLUMN = "row";
    static final String PROBLEMS_COLUMN = "problems";

    /** @param columns the ones found in the file, in its order */
    record Table(List<String> columns, List<Line> lines) {
    }

    /**
     * @param row     the row number in a spreadsheet. The heading is row 1.
     * @param cells   every known column. A cell that is missing or empty is "".
     * @param problem why the line itself is wrong, or null
     */
    record Line(int row, Map<String, String> cells, String problem) {

        String get(String column) {
            return cells.getOrDefault(column, "");
        }
    }

    /**
     * Refuses the whole file if it is not a UTF-8 CSV file with the right headings. The cells are only text
     * afterwards: whether a value makes sense is up to the caller.
     */
    static Table read(byte[] content, List<String> required, List<String> optional, int maximumRows) {

        // Ignoring empty lines here would shift the row numbers.
        CSVFormat format = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(false).get();

        try (CSVParser parser = CSVParser.parse(decode(content), format)) {

            List<String> headings = null;
            List<Line> lines = new ArrayList<>();

            for (CSVRecord record : parser) {
                List<String> cells = record.stream().map(Csv::unprotected).toList();

                if (headings == null) {
                    headings = headings(cells, required, optional);
                } else if (cells.stream().anyMatch(cell -> !cell.isEmpty())) {
                    if (lines.size() == maximumRows) {
                        throw refuse("The file has more than " + maximumRows + " rows. Split it into smaller files");
                    }
                    lines.add(line((int) record.getRecordNumber(), headings, cells));
                }
            }

            if (lines.isEmpty()) {
                throw refuse("The file has no rows below the headings");
            }

            return new Table(
                headings.stream().filter(heading -> required.contains(heading) || optional.contains(heading)).toList(),
                lines
            );
        } catch (IOException | UncheckedIOException e) {
            throw refuse("The file is not a valid CSV file. Check that every quotation mark is closed");
        }
    }

    /** Fails on bytes that are not UTF-8, instead of silently replacing letters in names. */
    private static String decode(byte[] content) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
            // PostgreSQL cannot store this character, and no text file has it.
            if (text.indexOf('\0') < 0) {
                return text.startsWith(BYTE_ORDER_MARK) ? text.substring(1) : text;
            }
        } catch (CharacterCodingException e) {
            // Same message as below.
        }
        throw refuse("This is not a UTF-8 CSV file. In Excel, save it as \"CSV UTF-8 (Comma delimited)\"");
    }

    private static List<String> headings(List<String> cells, List<String> required, List<String> optional) {

        List<String> headings = cells.stream()
                .map(cell -> cell.toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", "_"))
                .toList();
        List<String> named = headings.stream().filter(heading -> !heading.isEmpty()).toList();

        List<String> missing = required.stream().filter(column -> !named.contains(column)).toList();
        if (!missing.isEmpty()) {
            throw refuse("The first line must have the column names, separated by commas. Missing: "
                + String.join(", ", missing));
        }
        for (String heading : named) {
            // A misspelled optional column would otherwise be lost without a word.
            if (!required.contains(heading) && !optional.contains(heading)
                    && !heading.equals(ROW_COLUMN) && !heading.equals(PROBLEMS_COLUMN)) {
                throw refuse("Unknown column: " + (heading.length() > 40 ? heading.substring(0, 40) + "…" : heading));
            }
        }
        if (named.stream().distinct().count() < named.size()) {
            throw refuse("A column is in the file twice");
        }
        return headings;
    }

    private static Line line(int row, List<String> headings, List<String> cells) {

        Map<String, String> values = new LinkedHashMap<>();
        boolean extra = false;

        for (int i = 0; i < Math.max(headings.size(), cells.size()); i++) {
            String heading = i < headings.size() ? headings.get(i) : "";
            String cell = i < cells.size() ? cells.get(i) : "";
            if (heading.isEmpty()) {
                extra |= !cell.isEmpty();
            } else if (!heading.equals(ROW_COLUMN) && !heading.equals(PROBLEMS_COLUMN)) {
                values.put(heading, cell);
            }
        }

        return new Line(row, values, extra
            ? "This row has more cells than there are columns. Put quotation marks around text with a comma"
            : null);
    }

    /** Takes back the apostrophe that safe() added, so our own files can be uploaded again. */
    private static String unprotected(String cell) {
        String text = cell.strip();
        return text.startsWith("'") && isFormula(text.substring(1)) ? text.substring(1).strip() : text;
    }

    private static InvalidFieldsException refuse(String message) {
        return new InvalidFieldsException(message, Map.of("file", message));
    }
}
