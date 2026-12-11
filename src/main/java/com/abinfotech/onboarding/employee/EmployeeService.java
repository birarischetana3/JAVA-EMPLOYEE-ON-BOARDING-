package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.auth.Role;
import com.abinfotech.onboarding.auth.User;
import com.abinfotech.onboarding.auth.UserRepository;
import com.abinfotech.onboarding.common.PageResponse;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.DuplicateResourceException;
import com.abinfotech.onboarding.common.exception.ForbiddenException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.department.DepartmentRepository;
import com.abinfotech.onboarding.employee.EmployeeDtos.AssignmentRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeFilter;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeSummary;
import com.abinfotech.onboarding.employee.EmployeeDtos.HistoryEntry;
import com.abinfotech.onboarding.employee.EmployeeDtos.ManagerVerificationRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.RegistrationResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.SelfProfileUpdateRequest;
import com.abinfotech.onboarding.manager.Manager;
import com.abinfotech.onboarding.manager.ManagerRepository;
import com.abinfotech.onboarding.onboarding.OnboardingService;
import com.abinfotech.onboarding.onboarding.OnboardingStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class EmployeeService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeService.class);

    /** Columns the client may sort by (anything else is rejected, so users can't sort on hidden fields). */
    static final Set<String> SORTABLE = Set.of("fullName", "employeeCode", "dateOfJoining", "createdAt", "designation", "email");
    static final int MAX_PAGE_SIZE = 100;
    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmployeeRepository employees;
    private final DepartmentRepository departments;
    private final ManagerRepository managers;
    private final UserRepository users;
    private final EmployeeHistoryRepository historyRepo;
    private final AuditService audit;
    private final OnboardingService onboarding;
    private final AccessGuard guard;
    private final PasswordEncoder encoder;

    public EmployeeService(EmployeeRepository employees, DepartmentRepository departments, ManagerRepository managers,
                           UserRepository users, EmployeeHistoryRepository historyRepo, AuditService audit,
                           OnboardingService onboarding, AccessGuard guard, PasswordEncoder encoder) {
        this.employees = employees;
        this.departments = departments;
        this.managers = managers;
        this.users = users;
        this.historyRepo = historyRepo;
        this.audit = audit;
        this.onboarding = onboarding;
        this.guard = guard;
        this.encoder = encoder;
    }

    // ---------------------------------------------------------------- registration

    /**
     * Module 1: registers an employee, generates the EMP-YYYY-NNNN code, creates the six onboarding
     * tasks (stage 1 done), creates a login with a one-time temporary password, and writes a CREATED audit row.
     */
    @Transactional
    public RegistrationResponse register(EmployeeRequest req, CurrentUser by) {
        log.debug("[DEBUG][register] entry email={} dept={} by={}", req.email(), req.departmentId(), by.email());
        String email = normalizeEmail(req.email());
        if (employees.existsByEmailIgnoreCase(email) || users.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An employee with email " + email + " already exists");
        }
        validateDates(req.dateOfBirth(), req.dateOfJoining());

        Employee e = new Employee(req.fullName().trim(), email);
        applyCommonFields(e, req);
        employees.saveAndFlush(e); // flush so the database assigns the numeric id

        e.setEmployeeCode(generateCode(e));
        log.debug("[DEBUG][register] generated code={} for id={}", e.getEmployeeCode(), e.getId());

        onboarding.initialize(e, by.email());
        if (req.departmentId() != null) {
            e.setDepartment(findDepartment(req.departmentId()));
            onboarding.setStage(e, OnboardingStage.DEPARTMENT_ALLOCATION, true, by.email());
        }

        String tempPassword = generateTempPassword();
        User user = new User(email, encoder.encode(tempPassword), Role.EMPLOYEE, e);
        user.setMustChangePassword(true);
        users.save(user);

        audit.recordEvent(e, "CREATED", by.email());
        log.debug("[DEBUG][register] exit id={} code={} percent={}", e.getId(), e.getEmployeeCode(),
                OnboardingService.percentComplete(e));
        return new RegistrationResponse(EmployeeMapper.toResponse(e), email, tempPassword);
    }

    /** EMP-<joining year>-<id padded to 4 digits>. Unique because the id is the primary key. */
    static String generateCode(Employee e) {
        int year = e.getDateOfJoining() != null ? e.getDateOfJoining().getYear() : LocalDate.now().getYear();
        return String.format(Locale.ROOT, "EMP-%d-%04d", year, e.getId());
    }

    static String generateTempPassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        // guarantee at least one letter and one digit so it passes the password policy
        sb.append((char) ('a' + RANDOM.nextInt(26)));
        sb.append(RANDOM.nextInt(10));
        return sb.toString();
    }

    // ---------------------------------------------------------------- read

    /** Module 2/7: list with search, filters, sorting and pagination. Managers are limited to their department. */
    @Transactional(readOnly = true)
    public PageResponse<EmployeeSummary> list(EmployeeFilter filter, int page, int size, String sort, String dir,
                                              CurrentUser user) {
        log.debug("[DEBUG][list] entry filter={} page={} size={} sort={} {} user={}", filter, page, size, sort, dir, user.email());
        EmployeeFilter effective = filter;
        if (!user.isHr()) {
            Long dept = guard.managedDepartmentId(user)
                    .orElseThrow(() -> new ForbiddenException("Only HR and department managers can list employees"));
            effective = new EmployeeFilter(filter.q(), dept, filter.status(), filter.onboardingStatus(),
                    filter.joinedFrom(), filter.joinedTo());
            log.debug("[DEBUG][list] manager scope forced departmentId={}", dept);
        }
        Pageable pageable = buildPageable(page, size, sort, dir);
        Page<EmployeeSummary> result = employees.findAll(EmployeeSpecifications.matching(effective), pageable)
                .map(EmployeeMapper::toSummary);
        log.debug("[DEBUG][list] exit total={} returned={}", result.getTotalElements(), result.getNumberOfElements());
        return PageResponse.from(result);
    }

    static Pageable buildPageable(int page, int size, String sort, String dir) {
        if (page < 0) {
            throw new BusinessRuleException("page must be >= 0");
        }
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        String sortField = (sort == null || sort.isBlank()) ? "createdAt" : sort;
        if (!SORTABLE.contains(sortField)) {
            throw new BusinessRuleException("Cannot sort by '" + sortField + "'. Allowed: " + SORTABLE);
        }
        Sort.Direction direction = "asc".equalsIgnoreCase(dir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return PageRequest.of(page, safeSize, Sort.by(direction, sortField).and(Sort.by("id")));
    }

    @Transactional(readOnly = true)
    public EmployeeResponse get(Long id, CurrentUser user) {
        Employee e = load(id);
        guard.requireView(user, e);
        return EmployeeMapper.toResponse(e);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getSelf(CurrentUser user) {
        if (user.employeeId() == null) {
            throw new ResourceNotFoundException("Employee profile for user", user.email());
        }
        return EmployeeMapper.toResponse(load(user.employeeId()));
    }

    @Transactional(readOnly = true)
    public List<HistoryEntry> history(Long id) {
        load(id);
        return historyRepo.findByEmployeeIdOrderByCreatedAtDescIdDesc(id).stream().map(EmployeeMapper::toHistory).toList();
    }

    // ---------------------------------------------------------------- update

    /** HR full update (PUT). Every changed field is written to the audit trail. */
    @Transactional
    public EmployeeResponse update(Long id, EmployeeRequest req, CurrentUser by) {
        log.debug("[DEBUG][update] entry id={} by={}", id, by.email());
        Employee e = load(id);
        Map<String, String> before = e.snapshot();

        String email = normalizeEmail(req.email());
        if (!email.equalsIgnoreCase(e.getEmail())) {
            if (employees.existsByEmailIgnoreCaseAndIdNot(email, id) || users.existsByEmailIgnoreCase(email)) {
                throw new DuplicateResourceException("An employee with email " + email + " already exists");
            }
            users.findByEmployeeId(id).ifPresent(u -> u.setEmail(email));
            e.setEmail(email);
        }
        validateDates(req.dateOfBirth(), req.dateOfJoining());
        e.setFullName(req.fullName().trim());
        applyCommonFields(e, req);
        applyDepartment(e, req.departmentId(), by);
        resetManagerVerificationIfChanged(e, before);

        int changes = audit.recordChanges(e, before, e.snapshot(), by.email());
        log.debug("[DEBUG][update] exit id={} fieldsChanged={}", id, changes);
        return EmployeeMapper.toResponse(e);
    }

    /** Employee edits their own permitted fields only (contact, address, qualification). */
    @Transactional
    public EmployeeResponse updateSelf(SelfProfileUpdateRequest req, CurrentUser user) {
        log.debug("[DEBUG][updateSelf] entry user={}", user.email());
        if (user.employeeId() == null) {
            throw new ResourceNotFoundException("Employee profile for user", user.email());
        }
        Employee e = load(user.employeeId());
        Map<String, String> before = e.snapshot();
        e.setContactNumber(req.contactNumber().trim());
        e.setAddress(req.address().trim());
        e.setEducationalQualification(req.educationalQualification().trim());
        resetManagerVerificationIfChanged(e, before);
        int changes = audit.recordChanges(e, before, e.snapshot(), user.email());
        log.debug("[DEBUG][updateSelf] exit fieldsChanged={}", changes);
        return EmployeeMapper.toResponse(e);
    }

    /** Stage 4 (department) and stage 5 (reporting manager) in one call. Null fields are left unchanged. */
    @Transactional
    public EmployeeResponse assign(Long id, AssignmentRequest req, CurrentUser by) {
        log.debug("[DEBUG][assign] entry id={} req={}", id, req);
        Employee e = load(id);
        requireActive(e);
        Map<String, String> before = e.snapshot();
        if (req.departmentId() != null) {
            applyDepartment(e, req.departmentId(), by);
        }
        if (req.reportingManagerId() != null) {
            Manager m = managers.findById(req.reportingManagerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Manager", req.reportingManagerId()));
            if (m.getEmployee().getId().equals(e.getId())) {
                throw new BusinessRuleException("An employee cannot report to themselves");
            }
            e.setReportingManager(m);
            onboarding.setStage(e, OnboardingStage.MANAGER_ASSIGNMENT, true, by.email());
        }
        resetManagerVerificationIfChanged(e, before);
        audit.recordChanges(e, before, e.snapshot(), by.email());
        log.debug("[DEBUG][assign] exit dept={} manager={}", e.getDepartment() == null ? null : e.getDepartment().getId(),
                e.getReportingManager() == null ? null : e.getReportingManager().getId());
        return EmployeeMapper.toResponse(e);
    }

    /** Sets or clears the department and keeps stage 4 in sync. */
    private void applyDepartment(Employee e, Long departmentId, CurrentUser by) {
        Long current = e.getDepartment() == null ? null : e.getDepartment().getId();
        if (Objects.equals(current, departmentId)) {
            return;
        }
        Optional<Manager> managed = managers.findByEmployeeId(e.getId());
        if (managed.isPresent()) {
            throw new BusinessRuleException("This employee manages " + managed.get().getDepartment().getName()
                    + "; assign a different department manager before moving them");
        }
        e.setDepartment(departmentId == null ? null : findDepartment(departmentId));
        onboarding.setStage(e, OnboardingStage.DEPARTMENT_ALLOCATION, departmentId != null, by.email());
    }

    // ---------------------------------------------------------------- manager verification

    /**
     * The manager of the employee's department confirms (or withdraws confirmation of) the employee's
     * information. Separate from HR's document verification; it does not change onboarding stages.
     * Only that department's manager may do this, and never on their own record.
     */
    @Transactional
    public EmployeeResponse managerVerify(Long id, ManagerVerificationRequest req, CurrentUser user) {
        log.debug("[DEBUG][managerVerify] entry id={} verified={} by={}", id, req.verified(), user.email());
        Employee e = load(id);
        Long deptId = e.getDepartment() == null ? null : e.getDepartment().getId();
        boolean managesDept = deptId != null && guard.managedDepartmentId(user).map(deptId::equals).orElse(false);
        if (!managesDept) {
            throw new ForbiddenException("Only the manager of this employee's department can verify their information");
        }
        if (e.getId().equals(user.employeeId())) {
            throw new ForbiddenException("You cannot verify your own information");
        }
        requireActive(e);
        Map<String, String> before = e.snapshot();
        if (req.verified()) {
            String note = req.note() == null || req.note().isBlank() ? null : req.note().trim();
            e.markManagerVerified(user.email(), note);
        } else {
            e.clearManagerVerification();
        }
        audit.recordChanges(e, before, e.snapshot(), user.email());
        log.debug("[DEBUG][managerVerify] exit id={} managerVerified={}", id, e.isManagerVerified());
        return EmployeeMapper.toResponse(e);
    }

    /**
     * A confirmation applies to the details the manager saw. If any of them changed since, the
     * confirmation is withdrawn so the manager checks again.
     */
    private static void resetManagerVerificationIfChanged(Employee e, Map<String, String> before) {
        if (e.isManagerVerified() && !before.equals(e.snapshot())) {
            log.debug("[DEBUG][resetManagerVerificationIfChanged] details changed -> clearing confirmation for id={}", e.getId());
            e.clearManagerVerification();
        }
    }

    // ---------------------------------------------------------------- status

    /** DELETE = soft delete: marks the record inactive and disables the login. Data is kept for audit. */
    @Transactional
    public EmployeeResponse deactivate(Long id, CurrentUser by) {
        log.debug("[DEBUG][deactivate] entry id={} by={}", id, by.email());
        Employee e = load(id);
        if (e.getStatus() == EmployeeStatus.INACTIVE) {
            throw new BusinessRuleException("Employee is already inactive");
        }
        managers.findByEmployeeId(id).ifPresent(m -> {
            throw new BusinessRuleException("This employee manages " + m.getDepartment().getName()
                    + "; assign a different department manager first");
        });
        Map<String, String> before = e.snapshot();
        e.setStatus(EmployeeStatus.INACTIVE);
        users.findByEmployeeId(id).ifPresent(u -> u.setEnabled(false));
        audit.recordEvent(e, "DEACTIVATED", by.email());
        audit.recordChanges(e, before, e.snapshot(), by.email());
        log.debug("[DEBUG][deactivate] exit id={} status={}", id, e.getStatus());
        return EmployeeMapper.toResponse(e);
    }

    @Transactional
    public EmployeeResponse reactivate(Long id, CurrentUser by) {
        log.debug("[DEBUG][reactivate] entry id={}", id);
        Employee e = load(id);
        if (e.getStatus() == EmployeeStatus.ACTIVE) {
            throw new BusinessRuleException("Employee is already active");
        }
        Map<String, String> before = e.snapshot();
        e.setStatus(EmployeeStatus.ACTIVE);
        users.findByEmployeeId(id).ifPresent(u -> u.setEnabled(true));
        audit.recordEvent(e, "REACTIVATED", by.email());
        audit.recordChanges(e, before, e.snapshot(), by.email());
        return EmployeeMapper.toResponse(e);
    }

    // ---------------------------------------------------------------- helpers

    private void applyCommonFields(Employee e, EmployeeRequest req) {
        e.setContactNumber(req.contactNumber().trim());
        e.setDateOfBirth(req.dateOfBirth());
        e.setGender(req.gender());
        e.setAddress(req.address().trim());
        e.setEducationalQualification(req.educationalQualification().trim());
        e.setDesignation(req.designation().trim());
        e.setDateOfJoining(req.dateOfJoining());
        e.setEmploymentType(req.employmentType());
    }

    /** Employee must be at least 18 on the joining date. */
    static void validateDates(LocalDate dob, LocalDate joining) {
        if (dob.plusYears(18).isAfter(joining)) {
            throw new BusinessRuleException("Employee must be at least 18 years old on the date of joining");
        }
    }

    private void requireActive(Employee e) {
        if (e.getStatus() == EmployeeStatus.INACTIVE) {
            throw new BusinessRuleException("Employee " + e.getEmployeeCode() + " is inactive");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private Department findDepartment(Long id) {
        return departments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Department", id));
    }

    private Employee load(Long id) {
        return employees.findById(id).orElseThrow(() -> new ResourceNotFoundException("Employee", id));
    }
}
