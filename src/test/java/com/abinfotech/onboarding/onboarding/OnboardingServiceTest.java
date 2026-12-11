package com.abinfotech.onboarding.onboarding;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.auth.Role;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.ForbiddenException;
import com.abinfotech.onboarding.employee.Employee;
import com.abinfotech.onboarding.employee.EmployeeRepository;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.StatusUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OnboardingServiceTest {

    private final EmployeeRepository repo = mock(EmployeeRepository.class);
    private final AccessGuard guard = mock(AccessGuard.class);
    private final OnboardingService service = new OnboardingService(repo, guard);
    private final CurrentUser hr = new CurrentUser(1L, "hr@test", Role.HR, null);
    private Employee e;

    @BeforeEach
    void setUp() {
        e = new Employee("Test", "t@test");
        ReflectionTestUtils.setField(e, "id", 10L);
        service.initialize(e, "hr@test");
        when(repo.findById(10L)).thenReturn(Optional.of(e));
    }

    @Test
    void newEmployeeHasRegistrationDoneAnd17Percent() {
        step("tasks=%d percent=%d", e.getOnboardingTasks().size(), OnboardingService.percentComplete(e));
        assertThat(e.getOnboardingTasks()).hasSize(6);
        assertThat(OnboardingService.percentComplete(e)).isEqualTo(17);
        assertThat(e.getOnboardingStatus()).isEqualTo(OnboardingStatus.IN_PROGRESS);
    }

    @Test
    void cannotCompleteFinalStageEarly() {
        step("HR tries to mark stage 6 with stages 2-5 open");
        assertThatThrownBy(() -> service.updateStatus(10L,
                new StatusUpdateRequest(OnboardingStage.ONBOARDING_COMPLETED, true, null), hr))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Document Submission");
    }

    @Test
    void completingAllStagesFinishesOnboarding() {
        for (OnboardingStage s : OnboardingStage.values()) {
            if (s != OnboardingStage.REGISTRATION) {
                service.updateStatus(10L, new StatusUpdateRequest(s, true, null), hr);
                step("after %s percent=%d", s, OnboardingService.percentComplete(e));
            }
        }
        assertThat(OnboardingService.percentComplete(e)).isEqualTo(100);
        assertThat(e.getOnboardingStatus()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(e.getOnboardingCompletedAt()).isNotNull();
    }

    @Test
    void reopeningEarlierStageReopensCompletion() {
        for (OnboardingStage s : OnboardingStage.values()) {
            service.setStage(e, s, true, "hr");
        }
        step("reopen document verification");
        service.updateStatus(10L, new StatusUpdateRequest(OnboardingStage.DOCUMENT_VERIFICATION, false, null), hr);
        step("status=%s percent=%d", e.getOnboardingStatus(), OnboardingService.percentComplete(e));
        assertThat(e.getOnboardingStatus()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(OnboardingService.percentComplete(e)).isEqualTo(67);
    }

    @Test
    void registrationCannotBeReopened() {
        assertThatThrownBy(() -> service.updateStatus(10L,
                new StatusUpdateRequest(OnboardingStage.REGISTRATION, false, null), hr))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void managerMayOnlyAddRemarks() {
        CurrentUser mgr = new CurrentUser(2L, "m@test", Role.MANAGER, 99L);
        step("manager adds remarks");
        var res = service.updateStatus(10L, new StatusUpdateRequest(OnboardingStage.DOCUMENT_SUBMISSION, null, "Chase docs"), mgr);
        assertThat(res.tasks().get(1).remarks()).isEqualTo("Chase docs");
        step("manager tries to complete a stage");
        assertThatThrownBy(() -> service.updateStatus(10L,
                new StatusUpdateRequest(OnboardingStage.DOCUMENT_SUBMISSION, true, null), mgr))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void inactiveEmployeeCannotProgress() {
        e.setStatus(EmployeeStatus.INACTIVE);
        assertThatThrownBy(() -> service.updateStatus(10L,
                new StatusUpdateRequest(OnboardingStage.MANAGER_ASSIGNMENT, true, null), hr))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("deactivated");
    }
}
