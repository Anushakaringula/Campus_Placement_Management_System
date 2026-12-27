package com.iiitbasar.placement.service;

import com.iiitbasar.placement.exception.InvalidFieldsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The checks on content and file names, without a server. */
class PdfCheckTest {

    private static String problem(String content) {
        return PdfCheck.problem(content.getBytes(StandardCharsets.ISO_8859_1)).orElse(null);
    }

    @Test
    void acceptsNormalPdfs() {
        assertThat(problem("%PDF-1.4\nbinary \u00ff\u0000\n%%EOF")).isNull();
        // LaTeX adds an OpenAction, and a link can contain any word.
        assertThat(problem("%PDF-2.0\n/OpenAction [3 0 R /Fit] /URI (https://example.com/JavaScript/Launch)\n%%EOF\n\n"))
            .isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        ''                                                                | empty
        <html><script>alert(1)</script></html>                            | not a PDF
        PK zip %PDF-1.7 %%EOF                                             | not a PDF
        %PDF-1.7 cut off                                                  | damaged
        %PDF-1.7 trailer << /Encrypt 5 0 R >> %%EOF                       | password
        %PDF-1.7 << /S /JavaScript /JS (app.alert) >> %%EOF               | scripts
        %PDF-1.7 << /S/Launch /F (cmd.exe) >> %%EOF                       | scripts
        %PDF-1.7 << /Names << /EmbeddedFiles 4 0 R >> >> %%EOF            | attached
        """)
    void refusesEverythingElse(String content, String reason) {
        assertThat(problem(content)).contains(reason);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        cv.pdf                       | cv.pdf
        My CV (2).PDF                | My CV (2).pdf
        ../../etc/passwd.pdf         | passwd.pdf
        C:\\Users\\asha\\cv.pdf      | cv.pdf
        .pdf                         | resume.pdf
        résumé अनु.pdf               | résumé अनु.pdf
        """)
    void tidiesFileNames(String original, String expected) {
        assertThat(ResumeService.checkedFileName(original)).isEqualTo(expected);
    }

    @Test
    void removesInvisibleCharactersAndShortensNames() {
        // U+202E would show "gpj.exe.pdf" backwards.
        assertThat(ResumeService.checkedFileName("a\u202Eb\r\n\"c.pdf")).isEqualTo("abc.pdf");
        assertThat(ResumeService.checkedFileName("x".repeat(400) + ".pdf")).hasSize(150);
        assertThat(ResumeService.checkedFileName("x".repeat(145) + "😀😀.pdf")).isEqualTo("x".repeat(145) + ".pdf");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "cv", "cv.pdf.exe", "cv.docx"})
    void refusesOtherExtensions(String name) {
        assertThatThrownBy(() -> ResumeService.checkedFileName(name)).isInstanceOf(InvalidFieldsException.class);
    }
}
