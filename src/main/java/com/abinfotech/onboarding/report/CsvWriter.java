package com.abinfotech.onboarding.report;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.List;

/**
 * Minimal RFC 4180 CSV writer (file handling with java.io.Writer).
 * Also blocks "CSV injection": a cell starting with = + - @ (or tab/CR) is run as a formula by Excel,
 * so such cells get a leading apostrophe to force them to plain text.
 */
public final class CsvWriter {

    private CsvWriter() {
    }

    public static void write(Writer out, List<String> headers, List<? extends CsvExportable> rows) {
        try {
            writeLine(out, headers);
            for (CsvExportable row : rows) {
                writeLine(out, row.toCsvRow());
            }
            out.flush();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to write CSV", ex);
        }
    }

    private static void writeLine(Writer out, List<String> cells) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.write(',');
            }
            out.write(escape(cells.get(i)));
        }
        out.write("\r\n");
    }

    static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = value;
        char first = v.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            v = "'" + v;
        }
        boolean needsQuotes = v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0;
        if (needsQuotes) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
