package com.abinfotech.onboarding.onboarding;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OnboardingDtos {

    private OnboardingDtos() {
    }

    /**
     * PATCH body. {@code completed}: true = mark stage done, false = reopen, null = only save remarks.
     * Managers may only send remarks.
     */
    public record StatusUpdateRequest(
            @NotNull OnboardingStage stage,
            Boolean completed,
            @Size(max = 1000) String remarks) {
    }

    public record TaskView(OnboardingStage stage, int order, String label, String description, boolean completed,
                           LocalDateTime completedAt, String completedBy, String remarks, String remarksBy) {
    }

    public record ProgressResponse(Long employeeId, String employeeCode, String fullName, String departmentName,
                                   OnboardingStatus status, int percentComplete, List<TaskView> tasks) {
    }

    /** One row in the "pending onboarding" list. */
    public record PendingItem(Long employeeId, String employeeCode, String fullName, String departmentName,
                              LocalDate dateOfJoining, int percentComplete, List<String> pendingStages) {
    }
}
