package dev.leo.library.application.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/** Genera CSV compatible con Excel (UTF-8 con BOM) y neutraliza inyección de fórmulas. */
public final class CsvWriter {

    private CsvWriter() {}

    public static byte[] toBytes(List<String> header, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append(line(header));
        rows.forEach(r -> sb.append(line(r)));
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String line(List<String> cells) {
        return cells.stream().map(CsvWriter::escape).collect(Collectors.joining(",")) + "\r\n";
    }

    static String escape(String value) {
        if (value == null) return "";
        String v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r"))
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }
}