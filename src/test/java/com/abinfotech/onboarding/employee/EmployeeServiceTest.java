package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.auth.Role;
import com.abinfotech.onboarding.auth.User;
import com.abinfotech.onboarding.auth.UserRepository;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.DuplicateResourceException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.department.DepartmentRepository;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeRequest;
import com.abinfotech.onboarding.manager.ManagerRepository;
import com.abinfotech.onboarding.onboarding.OnboardingService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmployeeServiceTest {

    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final ManagerRepository managers = mock(ManagerRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final EmployeeHistoryRepository history = mock(EmployeeHistoryRepository.class);
    private final AuditService audit = new AuditService(history);
    private final OnboardingService onboarding = new OnboardingService(employees, mock(AccessGuard.class));
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final EmployeeService service = new EmployeeService(employees, departments, managers, users, history, audit,
            onboarding, mock(AccessGuard.class), encoder);
    private final CurrentUser hr = new CurrentUser(1L, "hr@test", Role.HR, null);

    private static EmployeeRequest request(String email) {
        return new EmployeeRequest("Isha Kapoor", email, "+919812345678", LocalDate.of(1999, 4, 12), Gender.FEMALE,
                "Mumbai", "B.Sc", null, "Data Engineer", LocalDate.of(2026, 12, 1), EmploymentType.FULL_TIME);
    }

    @Test
    void registerGeneratesCodeTasksLoginAndAudit() {
        when(employees.saveAndFlush(any())).thenAnswer(inv -> {
            Employee saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });
        step("register Isha with mixed-case email");
        var res = service.register(request("  Isha.Kapoor@Example.com "), hr);
        step("code=%s percent=%d tempPasswordLength=%d", res.employee().employeeCode(),
                res.employee().onboardingPercent(), res.temporaryPassword().length());

        assertThat(res.employee().employeeCode()).isEqualTo("EMP-2026-0007");
        assertThat(res.employee().email()).isEqualTo("isha.kapoor@example.com");
        assertThat(res.employee().onboardingPercent()).isEqualTo(17);

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(user.getValue().isMustChangePassword()).isTrue();
        assertThat(encoder.matches(res.temporaryPassword(), user.getValue().getPasswordHash())).isTrue();
        verify(history).save(any(EmployeeHistory.class));
    }

    @Test
    void duplicateEmailIsRejectedBeforeSaving() {
        when(employees.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);
        step("register with existing email");
        assertThatThrownBy(() -> service.register(request("dup@example.com"), hr))
                .isInstanceOf(DuplicateResourceException.class);
        verify(employees, never()).saveAndFlush(any());
    }

    @Test
    void underageEmployeeIsRejected() {
        var r = new EmployeeRequest("Kid", "kid@example.com", "+919812345678", LocalDate.of(2012, 1, 1), Gender.MALE,
                "Pune", "School", null, "Intern", LocalDate.of(2026, 12, 1), EmploymentType.INTERN);
        assertThatThrownBy(() -> service.register(r, hr)).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("18");
    }

    @Test
    void updateWritesOneHistoryRowPerChangedField() {
        Employee e = existing();
        when(employees.findById(5L)).thenReturn(Optional.of(e));
        var req = new EmployeeRequest("Isha K", "isha@example.com", "+919800000000", e.getDateOfBirth(), e.getGender(),
                e.getAddress(), e.getEducationalQualification(), null, e.getDesignation(), e.getDateOfJoining(),
                e.getEmploymentType());
        step("change name and contact only");
        service.update(5L, req, hr);
        ArgumentCaptor<Iterable<EmployeeHistory>> rows = ArgumentCaptor.captor();
        verify(history).saveAll(rows.capture());
        var list = new java.util.ArrayList<EmployeeHistory>();
        rows.getValue().forEach(list::add);
        list.forEach(h -> step("history: %s '%s' -> '%s'", h.getFieldName(), h.getOldValue(), h.getNewValue()));
        assertThat(list).extracting(EmployeeHistory::getFieldName).containsExactlyInAnyOrder("fullName", "contactNumber");
    }

    @Test
    void deactivateDisablesLogin() {
        Employee e = existing();
        User u = new User("isha@example.com", "x", Role.EMPLOYEE, e);
        when(employees.findById(5L)).thenReturn(Optional.of(e));
        when(users.findByEmployeeId(5L)).thenReturn(Optional.of(u));
        service.deactivate(5L, hr);
        step("status=%s userEnabled=%s", e.getStatus(), u.isEnabled());
        assertThat(e.getStatus()).isEqualTo(EmployeeStatus.INACTIVE);
        assertThat(u.isEnabled()).isFalse();
        step("deactivate again must fail");
        assertThatThrownBy(() -> service.deactivate(5L, hr)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void missingEmployeeGives404() {
        when(employees.findById(anyLong())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(404L, hr)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void pageableRejectsUnknownSortAndClampsSize() {
        step("sort by hidden field");
        assertThatThrownBy(() -> EmployeeService.buildPageable(0, 10, "passwordHash", "asc"))
                .isInstanceOf(BusinessRuleException.class);
        Pageable p = EmployeeService.buildPageable(0, 5000, "fullName", "asc");
        step("size 5000 clamped to %d", p.getPageSize());
        assertThat(p.getPageSize()).isEqualTo(EmployeeService.MAX_PAGE_SIZE);
    }

    @Test
    void tempPasswordMeetsPolicy() {
        for (int i = 0; i < 50; i++) {
            String pw = EmployeeService.generateTempPassword();
            assertThat(pw).hasSize(12).matches("^(?=.*[A-Za-z])(?=.*\\d).+$");
        }
        step("50 generated passwords all valid");
    }

    private Employee existing() {
        Employee e = new Employee("Isha Kapoor", "isha@example.com");
        ReflectionTestUtils.setField(e, "id", 5L);
        e.setContactNumber("+919812345678");
        e.setDateOfBirth(LocalDate.of(1999, 4, 12));
        e.setGender(Gender.FEMALE);
        e.setAddress("Mumbai");
        e.setEducationalQualification("B.Sc");
        e.setDesignation("Data Engineer");
        e.setDateOfJoining(LocalDate.of(2026, 12, 1));
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setEmployeeCode("EMP-2026-0005");
        onboarding.initialize(e, "hr");
        when(users.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        return e;
    }

    private static long anyLong() {
        return org.mockito.ArgumentMatchers.anyLong();
    }
}
