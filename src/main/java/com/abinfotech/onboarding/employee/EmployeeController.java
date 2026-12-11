package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.auth.CurrentUserProvider;
import com.abinfotech.onboarding.common.PageResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.AssignmentRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeFilter;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeSummary;
import com.abinfotech.onboarding.employee.EmployeeDtos.HistoryEntry;
import com.abinfotech.onboarding.employee.EmployeeDtos.ManagerVerificationRequest;
import com.abinfotech.onboarding.employee.EmployeeDtos.RegistrationResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.SelfProfileUpdateRequest;
import com.abinfotech.onboarding.onboarding.OnboardingStatus;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService service;
    private final CurrentUserProvider currentUser;

    public EmployeeController(EmployeeService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('HR')")
    public RegistrationResponse register(@Valid @RequestBody EmployeeRequest req) {
        return service.register(req, currentUser.get());
    }

    /** Search by name/code/email (q), filter by department/status/joining date, sort and page. */
    @GetMapping
    @PreAuthorize("hasAnyRole('HR','MANAGER')")
    public PageResponse<EmployeeSummary> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) OnboardingStatus onboardingStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate joinedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate joinedTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String dir) {
        EmployeeFilter filter = new EmployeeFilter(q, departmentId, status, onboardingStatus, joinedFrom, joinedTo);
        return service.list(filter, page, size, sort, dir, currentUser.get());
    }

    @GetMapping("/me")
    public EmployeeResponse me() {
        return service.getSelf(currentUser.get());
    }

    @PatchMapping("/me")
    @PreAuthorize("hasAnyRole('EMPLOYEE','MANAGER')")
    public EmployeeResponse updateMe(@Valid @RequestBody SelfProfileUpdateRequest req) {
        return service.updateSelf(req, currentUser.get());
    }

    @GetMapping("/{id}")
    public EmployeeResponse get(@PathVariable Long id) {
        return service.get(id, currentUser.get());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('HR')")
    public EmployeeResponse update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest req) {
        return service.update(id, req, currentUser.get());
    }

    /** Soft delete (deactivate). */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('HR')")
    public EmployeeResponse deactivate(@PathVariable Long id) {
        return service.deactivate(id, currentUser.get());
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('HR')")
    public EmployeeResponse reactivate(@PathVariable Long id) {
        return service.reactivate(id, currentUser.get());
    }

    @PatchMapping("/{id}/assignment")
    @PreAuthorize("hasRole('HR')")
    public EmployeeResponse assign(@PathVariable Long id, @RequestBody AssignmentRequest req) {
        return service.assign(id, req, currentUser.get());
    }

    /** Department manager confirms or withdraws confirmation of an employee's information. */
    @PatchMapping("/{id}/manager-verification")
    @PreAuthorize("hasRole('MANAGER')")
    public EmployeeResponse managerVerify(@PathVariable Long id, @Valid @RequestBody ManagerVerificationRequest req) {
        return service.managerVerify(id, req, currentUser.get());
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole('HR')")
    public List<HistoryEntry> history(@PathVariable Long id) {
        return service.history(id);
    }
}
