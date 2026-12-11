package com.abinfotech.onboarding.employee;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Writes the employee audit trail (employee_history table). */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final EmployeeHistoryRepository history;

    public AuditService(EmployeeHistoryRepository history) {
        this.history = history;
    }

    /**
     * Compares two snapshots and writes one UPDATED row per field whose value changed.
     * Returns how many rows were written (0 when nothing changed).
     */
    public int recordChanges(Employee employee, Map<String, String> before, Map<String, String> after, String changedBy) {
        log.debug("[DEBUG][recordChanges] entry employeeId={} by={}", employee.getId(), changedBy);
        List<EmployeeHistory> rows = new ArrayList<>();
        for (Map.Entry<String, String> entry : after.entrySet()) {
            String field = entry.getKey();
            String oldVal = before.get(field);
            String newVal = entry.getValue();
            if (!Objects.equals(oldVal, newVal)) {
                log.debug("[DEBUG][recordChanges] {}: '{}' -> '{}'", field, oldVal, newVal);
                rows.add(new EmployeeHistory(employee, "UPDATED", field, oldVal, newVal, changedBy));
            }
        }
        history.saveAll(rows);
        log.debug("[DEBUG][recordChanges] exit rowsWritten={}", rows.size());
        return rows.size();
    }

    /** Records a whole-record event such as CREATED or DEACTIVATED. */
    public void recordEvent(Employee employee, String action, String changedBy) {
        log.debug("[DEBUG][recordEvent] employeeId={} action={} by={}", employee.getId(), action, changedBy);
        history.save(new EmployeeHistory(employee, action, null, null, null, changedBy));
    }
}
