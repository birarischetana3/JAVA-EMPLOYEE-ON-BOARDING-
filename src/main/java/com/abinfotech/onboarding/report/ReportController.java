package com.abinfotech.onboarding.report;

import com.abinfotech.onboarding.auth.CurrentUserProvider;
import com.abinfotech.onboarding.report.ReportRows.ReportFilter;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/** JSON by default; add ?format=csv to download the same data as a CSV file. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ReportService service;
    private final CurrentUserProvider currentUser;

    public ReportController(ReportService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/employees")
    @PreAuthorize("hasAnyRole('HR','MANAGER')")
    public ResponseEntity<?> employees(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate joinedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate joinedTo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "json") String format) {
        var rows = service.employeeDirectory(new ReportFilter(departmentId, joinedFrom, joinedTo, status, q), currentUser.get());
        if ("csv".equalsIgnoreCase(format)) {
            return csv("employee-directory", ReportRows.EMPLOYEE_HEADERS, rows);
        }
        return ResponseEntity.ok(rows);
    }

    @GetMapping("/departments")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<?> departments(@RequestParam(defaultValue = "json") String format) {
        var rows = service.departmentReport();
        if ("csv".equalsIgnoreCase(format)) {
            return csv("department-report", ReportRows.DEPARTMENT_HEADERS, rows);
        }
        return ResponseEntity.ok(rows);
    }

    private ResponseEntity<byte[]> csv(String baseName, List<String> headers, List<? extends CsvExportable> rows) {
        StringWriter sw = new StringWriter();
        sw.write('﻿'); // UTF-8 byte-order mark so Excel shows non-English names correctly
        CsvWriter.write(sw, headers, rows);
        String filename = baseName + "-" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(sw.toString().getBytes(StandardCharsets.UTF_8));
    }
}
