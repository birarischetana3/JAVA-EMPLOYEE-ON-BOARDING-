package com.abinfotech.onboarding.department;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class DepartmentDtos {

    private DepartmentDtos() {
    }

    public record DepartmentRequest(
            @NotBlank @Size(min = 2, max = 100) String name,
            @Size(max = 500) String description,
            Boolean active) {
    }

    public record AssignManagerRequest(
            @NotNull Long employeeId,
            @Size(max = 100) String title) {
    }

    public record DepartmentResponse(Long id, String name, String description, boolean active,
                                     long employeeCount, Long managerId, String managerName) {
    }

    public record ManagerResponse(Long id, Long employeeId, String employeeCode, String name, String title,
                                  Long departmentId, String departmentName) {
    }
}
