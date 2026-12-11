package com.abinfotech.onboarding.dashboard;

import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.department.DepartmentRepository;
import com.abinfotech.onboarding.document.DocumentRepository;
import com.abinfotech.onboarding.document.VerificationStatus;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeSummary;
import com.abinfotech.onboarding.employee.EmployeeMapper;
import com.abinfotech.onboarding.employee.EmployeeRepository;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.employee.EmploymentType;
import com.abinfotech.onboarding.onboarding.OnboardingStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Module 6: every number on the dashboard is computed from the database at request time. */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    static final int NEWLY_ONBOARDED_DAYS = 30;

    private final EmployeeRepository employees;
    private final DepartmentRepository departments;
    private final DocumentRepository documents;

    public DashboardService(EmployeeRepository employees, DepartmentRepository departments, DocumentRepository documents) {
        this.employees = employees;
        this.departments = departments;
        this.documents = documents;
    }

    public record NameCount(String name, long count) {
    }

    public record DashboardSummary(
            long totalEmployees,
            long activeEmployees,
            long inactiveEmployees,
            long newlyOnboarded,
            long pendingOnboarding,
            long pendingDocumentVerification,
            int onboardingCompletionRate,
            List<NameCount> departmentCounts,
            List<NameCount> employmentTypeDistribution,
            List<EmployeeSummary> recentEmployees,
            Instant generatedAt) {
    }

    @Transactional(readOnly = true)
    public DashboardSummary summary() {
        log.debug("[DEBUG][summary] entry");
        long total = employees.count();
        long active = employees.countByStatus(EmployeeStatus.ACTIVE);
        long pending = employees.countByOnboardingStatusAndStatus(OnboardingStatus.IN_PROGRESS, EmployeeStatus.ACTIVE);
        long completedActive = employees.countByOnboardingStatusAndStatus(OnboardingStatus.COMPLETED, EmployeeStatus.ACTIVE);
        long newlyOnboarded = employees.countByOnboardingStatusAndOnboardingCompletedAtAfter(
                OnboardingStatus.COMPLETED, LocalDateTime.now().minusDays(NEWLY_ONBOARDED_DAYS));
        long pendingDocs = documents.countByVerificationStatus(VerificationStatus.PENDING);
        int completionRate = active == 0 ? 0 : (int) Math.round(completedActive * 100.0 / active);
        log.debug("[DEBUG][summary] total={} active={} pending={} completedActive={} rate={}%",
                total, active, pending, completedActive, completionRate);

        List<NameCount> deptCounts = departmentCounts();
        List<NameCount> typeDist = employmentTypeDistribution();
        List<EmployeeSummary> recent = employees.findTop5ByOrderByCreatedAtDesc().stream()
                .map(EmployeeMapper::toSummary)
                .toList();

        DashboardSummary out = new DashboardSummary(total, active, total - active, newlyOnboarded, pending, pendingDocs,
                completionRate, deptCounts, typeDist, recent, Instant.now());
        log.debug("[DEBUG][summary] exit departments={} recent={}", deptCounts.size(), recent.size());
        return out;
    }

    /**
     * Every department appears, even with zero employees: start from the grouped counts (HashMap),
     * then stream over all departments filling in 0 for missing ones, sorted by count descending.
     */
    List<NameCount> departmentCounts() {
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row : employees.countActiveByDepartment(EmployeeStatus.ACTIVE)) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return departments.findAll().stream()
                .map(Department::getName)
                .map(name -> new NameCount(name, counts.getOrDefault(name, 0L)))
                .sorted(Comparator.comparingLong(NameCount::count).reversed().thenComparing(NameCount::name))
                .toList();
    }

    List<NameCount> employmentTypeDistribution() {
        Map<EmploymentType, Long> counts = new HashMap<>();
        for (Object[] row : employees.countByEmploymentType(EmployeeStatus.ACTIVE)) {
            counts.put((EmploymentType) row[0], (Long) row[1]);
        }
        return Arrays.stream(EmploymentType.values())
                .map(t -> new NameCount(t.name(), counts.getOrDefault(t, 0L)))
                .toList();
    }
}
