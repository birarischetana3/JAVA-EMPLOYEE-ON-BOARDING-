package com.abinfotech.onboarding.auth;

import com.abinfotech.onboarding.common.exception.ForbiddenException;
import com.abinfotech.onboarding.employee.Employee;
import com.abinfotech.onboarding.manager.ManagerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

/**
 * Record-level access rules (prevents IDOR: changing an ID in the URL to see someone else's data).
 * - HR: every employee.
 * - MANAGER: themselves + employees of the department they manage.
 * - EMPLOYEE: only themselves.
 */
@Component
public class AccessGuard {

    private static final Logger log = LoggerFactory.getLogger(AccessGuard.class);

    private final ManagerRepository managers;

    public AccessGuard(ManagerRepository managers) {
        this.managers = managers;
    }

    /** Department the caller manages, if they are a manager with a department. */
    public Optional<Long> managedDepartmentId(CurrentUser user) {
        if (!user.isManager() || user.employeeId() == null) {
            return Optional.empty();
        }
        return managers.findByEmployeeId(user.employeeId()).map(m -> m.getDepartment().getId());
    }

    public boolean canView(CurrentUser user, Employee employee) {
        if (user.isHr()) {
            return true;
        }
        if (Objects.equals(user.employeeId(), employee.getId())) {
            return true;
        }
        Long deptId = employee.getDepartment() == null ? null : employee.getDepartment().getId();
        return deptId != null && managedDepartmentId(user).map(deptId::equals).orElse(false);
    }

    public void requireView(CurrentUser user, Employee employee) {
        if (!canView(user, employee)) {
            log.debug("[DEBUG][requireView] denied user={} employeeId={}", user.email(), employee.getId());
            throw new ForbiddenException("You cannot access this employee's records");
        }
    }

    /** Uploading documents: HR, or the employee themselves. */
    public void requireSelfOrHr(CurrentUser user, Employee employee) {
        if (!user.isHr() && !Objects.equals(user.employeeId(), employee.getId())) {
            throw new ForbiddenException("Only HR or the employee can do this");
        }
    }
}
