package com.abinfotech.onboarding.report;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.ForbiddenException;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.report.ReportRows.DepartmentReportRow;
import com.abinfotech.onboarding.report.ReportRows.EmployeeReportRow;
import com.abinfotech.onboarding.report.ReportRows.ReportFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Module 7 reports, written with plain JDBC (Connection / PreparedStatement / ResultSet) to show the
 * fundamentals underneath JPA. Every user value is bound with a "?" placeholder, never concatenated.
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);
    static final int MAX_ROWS = 5000;
    private static final long DEPT_TASK_TIMEOUT_SECONDS = 20;

    private final DataSource dataSource;
    private final ExecutorService executor;
    private final AccessGuard guard;

    public ReportService(DataSource dataSource, ExecutorService reportExecutor, AccessGuard guard) {
        this.dataSource = dataSource;
        this.executor = reportExecutor;
        this.guard = guard;
    }

    /** Employee directory with optional filters. Managers are forced to their own department. */
    public List<EmployeeReportRow> employeeDirectory(ReportFilter filter, CurrentUser user) {
        log.debug("[DEBUG][employeeDirectory] entry filter={} user={}", filter, user.email());
        ReportFilter f = filter;
        if (!user.isHr()) {
            Long dept = guard.managedDepartmentId(user)
                    .orElseThrow(() -> new ForbiddenException("Only HR and department managers can run reports"));
            f = new ReportFilter(dept, filter.joinedFrom(), filter.joinedTo(), filter.status(), filter.q());
        }
        if (f.status() != null) {
            try {
                EmployeeStatus.valueOf(f.status());
            } catch (IllegalArgumentException ex) {
                throw new BusinessRuleException("status must be ACTIVE or INACTIVE");
            }
        }

        StringBuilder sql = new StringBuilder("""
                SELECT e.employee_code, e.full_name, e.email, e.contact_number, d.name AS department_name,
                       e.designation, e.employment_type, e.date_of_joining, e.status, e.onboarding_status
                FROM employees e
                LEFT JOIN departments d ON d.id = e.department_id
                WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();
        if (f.departmentId() != null) {
            sql.append(" AND e.department_id = ?");
            params.add(f.departmentId());
        }
        if (f.joinedFrom() != null) {
            sql.append(" AND e.date_of_joining >= ?");
            params.add(Date.valueOf(f.joinedFrom()));
        }
        if (f.joinedTo() != null) {
            sql.append(" AND e.date_of_joining <= ?");
            params.add(Date.valueOf(f.joinedTo()));
        }
        if (f.status() != null) {
            sql.append(" AND e.status = ?");
            params.add(f.status());
        }
        if (f.q() != null && !f.q().isBlank()) {
            sql.append(" AND (LOWER(e.full_name) LIKE ? ESCAPE '!' OR LOWER(e.employee_code) LIKE ? ESCAPE '!')");
            String like = "%" + escapeLike(f.q().trim().toLowerCase(Locale.ROOT)) + "%";
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY department_name, e.full_name LIMIT ").append(MAX_ROWS);
        log.debug("[DEBUG][employeeDirectory] sql params={}", params);

        List<EmployeeReportRow> rows = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date doj = rs.getDate("date_of_joining");
                    rows.add(new EmployeeReportRow(rs.getString("employee_code"), rs.getString("full_name"),
                            rs.getString("email"), rs.getString("contact_number"), rs.getString("department_name"),
                            rs.getString("designation"), rs.getString("employment_type"),
                            doj == null ? null : doj.toLocalDate(), rs.getString("status"),
                            rs.getString("onboarding_status")));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Employee report query failed", ex);
        }
        log.debug("[DEBUG][employeeDirectory] exit rows={}", rows.size());
        return rows;
    }

    /**
     * Department-wise report. Multithreading: one task per department runs on the report thread pool,
     * each with its own JDBC connection; results are collected in the original order.
     */
    public List<DepartmentReportRow> departmentReport() {
        log.debug("[DEBUG][departmentReport] entry");
        List<Object[]> departments = new ArrayList<>();
        String listSql = """
                SELECT d.id, d.name, me.full_name AS manager_name
                FROM departments d
                LEFT JOIN managers m ON m.department_id = d.id
                LEFT JOIN employees me ON me.id = m.employee_id
                ORDER BY d.name
                """;
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(listSql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                departments.add(new Object[]{rs.getLong("id"), rs.getString("name"), rs.getString("manager_name")});
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Department list query failed", ex);
        }

        List<Future<DepartmentReportRow>> futures = new ArrayList<>();
        for (Object[] d : departments) {
            Callable<DepartmentReportRow> task = () -> statsFor((Long) d[0], (String) d[1], (String) d[2]);
            futures.add(executor.submit(task));
        }
        List<DepartmentReportRow> rows = new ArrayList<>();
        for (Future<DepartmentReportRow> fut : futures) {
            try {
                rows.add(fut.get(DEPT_TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                futures.forEach(other -> other.cancel(true));
                throw new IllegalStateException("Department report interrupted", ex);
            } catch (ExecutionException | TimeoutException ex) {
                futures.forEach(other -> other.cancel(true));
                throw new IllegalStateException("Department report failed", ex);
            }
        }
        log.debug("[DEBUG][departmentReport] exit departments={}", rows.size());
        return rows;
    }

    private DepartmentReportRow statsFor(Long deptId, String name, String manager) throws SQLException {
        log.debug("[DEBUG][statsFor] dept={} thread={}", name, Thread.currentThread().getName());
        String sql = """
                SELECT COUNT(*) AS total,
                       SUM(CASE WHEN e.status = 'ACTIVE' THEN 1 ELSE 0 END) AS active_count,
                       SUM(CASE WHEN e.status = 'INACTIVE' THEN 1 ELSE 0 END) AS inactive_count,
                       SUM(CASE WHEN e.status = 'ACTIVE' AND e.onboarding_status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed_count,
                       SUM(CASE WHEN e.status = 'ACTIVE' AND e.onboarding_status = 'IN_PROGRESS' THEN 1 ELSE 0 END) AS in_progress_count,
                       (SELECT COUNT(*) FROM documents doc JOIN employees e2 ON e2.id = doc.employee_id
                         WHERE e2.department_id = ? AND doc.verification_status = 'PENDING') AS docs_pending
                FROM employees e
                WHERE e.department_id = ?
                """;
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, deptId);
            ps.setLong(2, deptId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new DepartmentReportRow(deptId, name, manager, rs.getLong("total"), rs.getLong("active_count"),
                        rs.getLong("inactive_count"), rs.getLong("completed_count"), rs.getLong("in_progress_count"),
                        rs.getLong("docs_pending"));
            }
        }
    }

    static String escapeLike(String s) {
        return s.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
