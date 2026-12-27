package com.iiitbasar.placement.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvTest {

    @Test
    void textThatASpreadsheetWouldRunGetsAnApostrophe() {
        for (String text : new String[] {"=1+1", "+91", "-5", "@SUM(A1)", "  =1", "\t1", "\r=1", "\n1"}) {
            assertThat(Csv.safe(text)).isEqualTo("'" + text);
        }
    }

    @Test
    void otherValuesStayAsTheyAre() {
        for (Object value : new Object[] {"Ravi = Rao", "a@example.com", "", " ", 5L, new BigDecimal("-1.50")}) {
            assertThat(Csv.safe(value)).isEqualTo(value);
        }
        assertThat(Csv.safe(null)).isNull();
    }

    private static Csv.Table read(String text) {
        return Csv.read(text.getBytes(StandardCharsets.UTF_8), List.of("a", "b"), List.of("c"), 3);
    }

    @Test
    void readsQuotesCommasLineBreaksAndMissingCells() {
        Csv.Table table = read("\uFEFFA, B ,c\r\n\"x, y\",\"say \"\"hi\"\"\",\"two\nlines\"\r\n\r\n మాన ,1\r\n,,\r\n");
        assertThat(table.columns()).containsExactly("a", "b", "c");
        assertThat(table.lines()).hasSize(2);
        assertThat(table.lines().get(0).cells()).isEqualTo(Map.of("a", "x, y", "b", "say \"hi\"", "c", "two\nlines"));
        // The empty line counts, so the number is the one that a spreadsheet shows.
        assertThat(table.lines().get(1).row()).isEqualTo(4);
        assertThat(table.lines().get(1).get("a")).isEqualTo("మాన");
        assertThat(table.lines().get(1).get("c")).isEmpty();
    }

    @Test
    void reportsALineWithTooManyCells() {
        assertThat(read("a,b\n1,2,3").lines().getFirst().problem()).contains("more cells");
        assertThat(read("a,b,\n1,2,").lines().getFirst().problem()).isNull();
    }

    @Test
    void whatWeProtectedIsReadBackAsItWas() {
        byte[] file = Csv.write(printer -> {
            Csv.row(printer, "a", "b");
            Csv.row(printer, "=1+1", "O'Neil");
        });
        Csv.Line line = Csv.read(file, List.of("a", "b"), List.of(), 3).lines().getFirst();
        assertThat(line.get("a")).isEqualTo("=1+1");
        assertThat(line.get("b")).isEqualTo("O'Neil");
    }

    @Test
    void refusesFilesThatCannotBeRead() {
        for (String[] wrong : new String[][] {
                {"", "no rows"}, {"a,b\n", "no rows"}, {"a\n1", "Missing: b"}, {"a,b,typo\n1,2,3", "Unknown column: typo"},
                {"a,b,a\n1,2,3", "twice"}, {"a,b\n1,2\n1,2\n1,2\n1,2", "more than 3 rows"},
                {"a,b\n\"1,2", "quotation mark"}, {"a,b\n1,\0", "UTF-8"}}) {
            assertThatThrownBy(() -> read(wrong[0])).hasMessageContaining(wrong[1]);
        }
        assertThatThrownBy(() -> Csv.read("a,b\né,1".getBytes(StandardCharsets.ISO_8859_1), List.of("a", "b"), List.of(), 3))
            .hasMessageContaining("UTF-8");
    }
}
