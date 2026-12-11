package com.abinfotech.onboarding.report;

import java.time.LocalDate;
import java.util.List;

public final class ReportRows {

    private ReportRows() {
    }

    public static final List<String> EMPLOYEE_HEADERS = List.of("Employee ID", "Full Name", "Email", "Contact",
            "Department", "Designation", "Employment Type", "Date of Joining", "Status", "Onboarding Status");

    public static final List<String> DEPARTMENT_HEADERS = List.of("Department", "Manager", "Total Employees",
            "Active", "Inactive", "Onboarding Completed", "Onboarding In Progress", "Documents Pending Verification");

    public record EmployeeReportRow(String employeeCode, String fullName, String email, String contactNumber,
                                    String department, String designation, String employmentType,
                                    LocalDate dateOfJoining, String status, String onboardingStatus) implements CsvExportable {
        @Override
        public List<String> toCsvRow() {
            return java.util.Arrays.asList(employeeCode, fullName, email, contactNumber, department, designation,
                    employmentType, dateOfJoining == null ? null : dateOfJoining.toString(), status, onboardingStatus);
        }
    }

    public record DepartmentReportRow(Long departmentId, String department, String manager, long total, long active,
                                      long inactive, long onboardingCompleted, long onboardingInProgress,
                                      long documentsPending) implements CsvExportable {
        @Override
        public List<String> toCsvRow() {
            return java.util.Arrays.asList(department, manager, String.valueOf(total), String.valueOf(active),
                    String.valueOf(inactive), String.valueOf(onboardingCompleted),
                    String.valueOf(onboardingInProgress), String.valueOf(documentsPending));
        }
    }

    public record ReportFilter(Long departmentId, LocalDate joinedFrom, LocalDate joinedTo, String status, String q) {
    }
}
