package com.abinfotech.onboarding.onboarding;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.ForbiddenException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.employee.Employee;
import com.abinfotech.onboarding.employee.EmployeeRepository;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.PendingItem;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.ProgressResponse;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.StatusUpdateRequest;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.TaskView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Six-stage onboarding workflow.
 * Stages 1, 2, 3, 4 and 5 can be completed automatically by events elsewhere (registration, document
 * upload/verification, department and manager assignment) or manually by HR. Stage 6 is HR's final
 * sign-off and is only allowed once stages 1-5 are done.
 */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);
    private static final int TOTAL_STAGES = OnboardingStage.values().length;
    private static final int MAX_PENDING = 200;

    private final EmployeeRepository employees;
    private final AccessGuard guard;

    public OnboardingService(EmployeeRepository employees, AccessGuard guard) {
        this.employees = employees;
        this.guard = guard;
    }

    /** completed stages / 6, as a whole percentage (0-100). */
    public static int percentComplete(Employee e) {
        long done = e.getOnboardingTasks().stream().filter(OnboardingTask::isCompleted).count();
        return (int) Math.round(done * 100.0 / TOTAL_STAGES);
    }

    /** Creates the six checklist rows for a new employee and marks stage 1 (registration) done. */
    public void initialize(Employee e, String by) {
        log.debug("[DEBUG][initialize] entry employeeId={}", e.getId());
        for (OnboardingStage stage : OnboardingStage.values()) {
            e.getOnboardingTasks().add(new OnboardingTask(e, stage));
        }
        setStage(e, OnboardingStage.REGISTRATION, true, by);
        log.debug("[DEBUG][initialize] exit percent={}", percentComplete(e));
    }

    /**
     * Marks a stage done or reopens it, then recalculates the employee's overall status.
     * Reopening any of stages 1-5 also reopens stage 6, because onboarding is no longer complete.
     */
    public void setStage(Employee e, OnboardingStage stage, boolean completed, String by) {
        OnboardingTask task = task(e, stage);
        log.debug("[DEBUG][setStage] employeeId={} stage={} {} -> {}", e.getId(), stage, task.isCompleted(), completed);
        if (completed && !task.isCompleted()) {
            task.markCompleted(by);
        } else if (!completed && task.isCompleted()) {
            task.reopen();
            if (stage != OnboardingStage.ONBOARDING_COMPLETED) {
                task(e, OnboardingStage.ONBOARDING_COMPLETED).reopen();
            }
        }
        refreshOverallStatus(e);
    }

    private void refreshOverallStatus(Employee e) {
        boolean done = task(e, OnboardingStage.ONBOARDING_COMPLETED).isCompleted();
        if (done && e.getOnboardingStatus() != OnboardingStatus.COMPLETED) {
            e.setOnboardingStatus(OnboardingStatus.COMPLETED);
            e.setOnboardingCompletedAt(LocalDateTime.now());
        } else if (!done) {
            e.setOnboardingStatus(OnboardingStatus.IN_PROGRESS);
            e.setOnboardingCompletedAt(null);
        }
        log.debug("[DEBUG][refreshOverallStatus] employeeId={} status={} percent={}", e.getId(),
                e.getOnboardingStatus(), percentComplete(e));
    }

    private OnboardingTask task(Employee e, OnboardingStage stage) {
        return e.getOnboardingTasks().stream()
                .filter(t -> t.getStage() == stage)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing onboarding task " + stage + " for employee " + e.getId()));
    }

    /** PATCH /api/onboarding/{id}/status */
    @Transactional
    public ProgressResponse updateStatus(Long employeeId, StatusUpdateRequest req, CurrentUser user) {
        log.debug("[DEBUG][updateStatus] entry employeeId={} req={} by={}", employeeId, req, user.email());
        Employee e = load(employeeId);
        guard.requireView(user, e);
        if (user.isEmployee()) {
            throw new ForbiddenException("Employees cannot change onboarding status");
        }
        if (user.isManager() && req.completed() != null) {
            throw new ForbiddenException("Managers may add remarks but cannot change stage completion");
        }
        if (user.isManager() && e.getId().equals(user.employeeId())) {
            throw new ForbiddenException("You cannot add remarks to your own onboarding");
        }
        if (req.completed() != null) {
            validateTransition(e, req.stage(), req.completed());
            setStage(e, req.stage(), req.completed(), user.email());
        }
        if (req.remarks() != null) {
            task(e, req.stage()).addRemarks(req.remarks().isBlank() ? null : req.remarks().trim(), user.email());
        }
        ProgressResponse out = toProgress(e);
        log.debug("[DEBUG][updateStatus] exit percent={} status={}", out.percentComplete(), out.status());
        return out;
    }

    private void validateTransition(Employee e, OnboardingStage stage, boolean completed) {
        if (e.getStatus() == EmployeeStatus.INACTIVE) {
            throw new BusinessRuleException("Cannot change onboarding of a deactivated employee");
        }
        if (stage == OnboardingStage.REGISTRATION && !completed) {
            throw new BusinessRuleException("Registration stage cannot be reopened");
        }
        if (stage == OnboardingStage.ONBOARDING_COMPLETED && completed) {
            List<String> missing = e.getOnboardingTasks().stream()
                    .filter(t -> t.getStage() != OnboardingStage.ONBOARDING_COMPLETED && !t.isCompleted())
                    .map(t -> t.getStage().getLabel())
                    .toList();
            if (!missing.isEmpty()) {
                throw new BusinessRuleException("Complete these stages first: " + String.join(", ", missing));
            }
        }
    }

    @Transactional(readOnly = true)
    public ProgressResponse progress(Long employeeId, CurrentUser user) {
        Employee e = load(employeeId);
        guard.requireView(user, e);
        return toProgress(e);
    }

    /**
     * Active employees whose onboarding isn't finished, oldest joiners first.
     * Managers only see their own department.
     */
    @Transactional(readOnly = true)
    public List<PendingItem> pending(CurrentUser user) {
        log.debug("[DEBUG][pending] entry user={} role={}", user.email(), user.role());
        PageRequest page = PageRequest.of(0, MAX_PENDING, Sort.by("dateOfJoining").ascending());
        List<Employee> list;
        if (user.isHr()) {
            list = employees.findByOnboardingStatusAndStatus(OnboardingStatus.IN_PROGRESS, EmployeeStatus.ACTIVE, page);
        } else {
            Optional<Long> dept = guard.managedDepartmentId(user);
            if (dept.isEmpty()) {
                throw new ForbiddenException("Only HR and department managers can view pending onboarding");
            }
            list = employees.findByOnboardingStatusAndStatusAndDepartmentId(OnboardingStatus.IN_PROGRESS,
                    EmployeeStatus.ACTIVE, dept.get(), page);
        }
        List<PendingItem> out = list.stream().map(e -> new PendingItem(
                e.getId(), e.getEmployeeCode(), e.getFullName(),
                e.getDepartment() == null ? null : e.getDepartment().getName(),
                e.getDateOfJoining(), percentComplete(e),
                e.getOnboardingTasks().stream()
                        .filter(t -> !t.isCompleted())
                        .sorted(Comparator.comparingInt(t -> t.getStage().getOrder()))
                        .map(t -> t.getStage().getLabel())
                        .toList()
        )).toList();
        log.debug("[DEBUG][pending] exit count={}", out.size());
        return out;
    }

    public ProgressResponse toProgress(Employee e) {
        List<TaskView> tasks = e.getOnboardingTasks().stream()
                .sorted(Comparator.comparingInt(t -> t.getStage().getOrder()))
                .map(t -> new TaskView(t.getStage(), t.getStage().getOrder(), t.getStage().getLabel(),
                        t.getStage().getDescription(), t.isCompleted(), t.getCompletedAt(), t.getCompletedBy(),
                        t.getRemarks(), t.getRemarksBy()))
                .toList();
        return new ProgressResponse(e.getId(), e.getEmployeeCode(), e.getFullName(),
                e.getDepartment() == null ? null : e.getDepartment().getName(),
                e.getOnboardingStatus(), percentComplete(e), tasks);
    }

    private Employee load(Long id) {
        return employees.findById(id).orElseThrow(() -> new ResourceNotFoundException("Employee", id));
    }
}
