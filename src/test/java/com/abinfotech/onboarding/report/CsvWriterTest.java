package com.abinfotech.onboarding.report;

import com.abinfotech.onboarding.report.ReportRows.EmployeeReportRow;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.time.LocalDate;
import java.util.List;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    @Test
    void plainValuesAreWrittenAsIs() {
        step("escape plain value");
        assertThat(CsvWriter.escape("Neha")).isEqualTo("Neha");
        assertThat(CsvWriter.escape(null)).isEmpty();
    }

    @Test
    void commasAndQuotesAreQuoted() {
        step("value with comma and quote");
        String out = CsvWriter.escape("Pune, \"MH\"");
        step("result: %s", out);
        assertThat(out).isEqualTo("\"Pune, \"\"MH\"\"\"");
    }

    @Test
    void formulaCellsAreNeutralised() {
        for (String evil : List.of("=HYPERLINK(\"http://x\")", "+1+1", "-2", "@SUM(A1)")) {
            String out = CsvWriter.escape(evil);
            step("%s -> %s", evil, out);
            assertThat(out).doesNotStartWith("=").doesNotStartWith("+").doesNotStartWith("@");
            assertThat(out.replace("\"", "")).startsWith("'");
        }
    }

    @Test
    void writesHeaderAndRows() {
        StringWriter sw = new StringWriter();
        EmployeeReportRow row = new EmployeeReportRow("EMP-2026-0001", "Neha", "n@x.com", "9876543210", "Finance",
                "Accountant", "FULL_TIME", LocalDate.of(2026, 1, 5), "ACTIVE", "COMPLETED");
        CsvWriter.write(sw, ReportRows.EMPLOYEE_HEADERS, List.of(row));
        String[] lines = sw.toString().split("\r\n");
        step("lines: %d", lines.length);
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).startsWith("Employee ID,Full Name");
        assertThat(lines[1]).isEqualTo("EMP-2026-0001,Neha,n@x.com,9876543210,Finance,Accountant,FULL_TIME,2026-01-05,ACTIVE,COMPLETED");
    }
}
