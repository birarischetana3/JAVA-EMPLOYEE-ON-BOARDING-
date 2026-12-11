package com.abinfotech.onboarding.department;

import com.abinfotech.onboarding.auth.Role;
import com.abinfotech.onboarding.auth.UserRepository;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.DuplicateResourceException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.department.DepartmentDtos.AssignManagerRequest;
import com.abinfotech.onboarding.department.DepartmentDtos.DepartmentRequest;
import com.abinfotech.onboarding.department.DepartmentDtos.DepartmentResponse;
import com.abinfotech.onboarding.department.DepartmentDtos.ManagerResponse;
import com.abinfotech.onboarding.employee.Employee;
import com.abinfotech.onboarding.employee.EmployeeRepository;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.manager.Manager;
import com.abinfotech.onboarding.manager.ManagerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class DepartmentService {

    private static final Logger log = LoggerFactory.getLogger(DepartmentService.class);

    private final DepartmentRepository departments;
    private final EmployeeRepository employees;
    private final ManagerRepository managers;
    private final UserRepository users;

    public DepartmentService(DepartmentRepository departments, EmployeeRepository employees,
                             ManagerRepository managers, UserRepository users) {
        this.departments = departments;
        this.employees = employees;
        this.managers = managers;
        this.users = users;
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest req) {
        log.debug("[DEBUG][create] entry name={}", req.name());
        String name = req.name().trim();
        if (departments.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Department '" + name + "' already exists");
        }
        Department d = new Department(name, blankToNull(req.description()));
        if (req.active() != null) {
            d.setActive(req.active());
        }
        departments.save(d);
        log.debug("[DEBUG][create] exit id={}", d.getId());
        return toResponse(d, 0L);
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest req) {
        log.debug("[DEBUG][update] entry id={} name={}", id, req.name());
        Department d = load(id);
        String name = req.name().trim();
        if (departments.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("Department '" + name + "' already exists");
        }
        d.setName(name);
        d.setDescription(blankToNull(req.description()));
        if (req.active() != null) {
            d.setActive(req.active());
        }
        return toResponse(d, employees.countByDepartmentId(id));
    }

    /** All departments with their active employee count (department-wise count) and manager. */
    @Transactional(readOnly = true)
    public List<DepartmentResponse> list() {
        Map<Long, Long> counts = activeCountsByDepartmentId();
        List<DepartmentResponse> out = departments.findAllByOrderByNameAsc().stream()
                .map(d -> toResponse(d, counts.getOrDefault(d.getId(), 0L)))
                .toList();
        log.debug("[DEBUG][list] departments={} counts={}", out.size(), counts);
        return out;
    }

    @Transactional(readOnly = true)
    public DepartmentResponse get(Long id) {
        Department d = load(id);
        return toResponse(d, activeCountsByDepartmentId().getOrDefault(id, 0L));
    }

    /**
     * Makes an employee the department's manager. The employee must already belong to that department.
     * The previous manager (if any) is demoted to EMPLOYEE; employees reporting to this department's
     * manager position automatically report to the new person.
     */
    @Transactional
    public ManagerResponse assignManager(Long departmentId, AssignManagerRequest req) {
        log.debug("[DEBUG][assignManager] entry dept={} employee={}", departmentId, req.employeeId());
        Department d = load(departmentId);
        Employee e = employees.findById(req.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", req.employeeId()));
        if (e.getStatus() != EmployeeStatus.ACTIVE) {
            throw new BusinessRuleException("Only active employees can be managers");
        }
        if (e.getDepartment() == null || !Objects.equals(e.getDepartment().getId(), departmentId)) {
            throw new BusinessRuleException("Allocate the employee to " + d.getName() + " before making them its manager");
        }
        managers.findByEmployeeId(e.getId())
                .filter(m -> !m.getDepartment().getId().equals(departmentId))
                .ifPresent(m -> {
                    throw new BusinessRuleException(e.getFullName() + " already manages " + m.getDepartment().getName());
                });

        Manager manager = managers.findByDepartmentId(departmentId).orElse(null);
        if (manager == null) {
            manager = managers.save(new Manager(e, d, blankToNull(req.title())));
        } else {
            Employee previous = manager.getEmployee();
            if (!previous.getId().equals(e.getId())) {
                users.findByEmployeeId(previous.getId()).ifPresent(u -> u.setRole(Role.EMPLOYEE));
                log.debug("[DEBUG][assignManager] demoted previous manager employeeId={}", previous.getId());
                manager.setEmployee(e);
            }
            manager.setTitle(blankToNull(req.title()));
        }
        users.findByEmployeeId(e.getId()).ifPresent(u -> u.setRole(Role.MANAGER));
        log.debug("[DEBUG][assignManager] exit managerId={} employee={}", manager.getId(), e.getId());
        return toManagerResponse(manager);
    }

    @Transactional(readOnly = true)
    public List<ManagerResponse> listManagers() {
        return managers.findAll().stream().map(this::toManagerResponse).toList();
    }

    /** HashMap of departmentId -> active employee count, built from one grouped query. */
    private Map<Long, Long> activeCountsByDepartmentId() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : employees.countActiveByDepartmentId(EmployeeStatus.ACTIVE)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private DepartmentResponse toResponse(Department d, long count) {
        Manager m = d.getId() == null ? null : managers.findByDepartmentId(d.getId()).orElse(null);
        return new DepartmentResponse(d.getId(), d.getName(), d.getDescription(), d.isActive(), count,
                m == null ? null : m.getId(), m == null ? null : m.getEmployee().getFullName());
    }

    private ManagerResponse toManagerResponse(Manager m) {
        return new ManagerResponse(m.getId(), m.getEmployee().getId(), m.getEmployee().getEmployeeCode(),
                m.getEmployee().getFullName(), m.getTitle(), m.getDepartment().getId(), m.getDepartment().getName());
    }

    private Department load(Long id) {
        return departments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Department", id));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
