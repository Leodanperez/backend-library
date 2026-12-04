package dev.leo.library.application.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    @Test
    void escape_neutralizesFormulaInjection() {
        assertThat(CsvWriter.escape("=SUM(A1:A2)")).isEqualTo("'=SUM(A1:A2)");
        assertThat(CsvWriter.escape("@cmd")).isEqualTo("'@cmd");
    }

    @Test
    void escape_quotesCommasAndQuotes() {
        assertThat(CsvWriter.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvWriter.escape("di \"x\"")).isEqualTo("\"di \"\"x\"\"\"");
    }

    @Test
    void escape_nullBecomesEmpty() {
        assertThat(CsvWriter.escape(null)).isEmpty();
    }

    @Test
    void toBytes_startsWithBomAndHasHeaderAndRows() {
        String csv = new String(CsvWriter.toBytes(List.of("A", "B"), List.of(List.of("1", "2"))), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF").contains("A,B\r\n").contains("1,2\r\n");
    }
}