package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.onboarding.OnboardingStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * DTOs keep the API separate from the database entities: clients can only send the fields listed
 * here, so they can never set things like status, employee code or onboarding progress directly.
 */
public final class EmployeeDtos {

    private EmployeeDtos() {
    }

    static final String PHONE_REGEX = "^\\+?[0-9]{10,15}$";
    static final String NAME_REGEX = "^[\\p{L} .'-]+$";

    /** Used for both registration (POST) and full update (PUT). */
    public record EmployeeRequest(
            @NotBlank @Size(min = 2, max = 120) @Pattern(regexp = NAME_REGEX, message = "may contain only letters, spaces, . ' -")
            String fullName,
            @NotBlank @Email @Size(max = 150)
            String email,
            @NotBlank @Pattern(regexp = PHONE_REGEX, message = "must be 10-15 digits, optional leading +")
            String contactNumber,
            @NotNull @Past
            LocalDate dateOfBirth,
            @NotNull
            Gender gender,
            @NotBlank @Size(max = 500)
            String address,
            @NotBlank @Size(max = 200)
            String educationalQualification,
            Long departmentId,
            @NotBlank @Size(max = 100)
            String designation,
            @NotNull
            LocalDate dateOfJoining,
            @NotNull
            EmploymentType employmentType) {
    }

    /** Fields an employee may change on their own profile. */
    public record SelfProfileUpdateRequest(
            @NotBlank @Pattern(regexp = PHONE_REGEX, message = "must be 10-15 digits, optional leading +")
            String contactNumber,
            @NotBlank @Size(max = 500)
            String address,
            @NotBlank @Size(max = 200)
            String educationalQualification) {
    }

    /** Manager confirms (true) or withdraws (false) their check of the employee's information. */
    public record ManagerVerificationRequest(
            @NotNull Boolean verified,
            @Size(max = 500) String note) {
    }

    /** Department allocation (stage 4) and reporting-manager assignment (stage 5). */
    public record AssignmentRequest(Long departmentId, Long reportingManagerId) {
    }

    public record Ref(Long id, String name) {
    }

    public record EmployeeResponse(
            Long id,
            String employeeCode,
            String fullName,
            String email,
            String contactNumber,
            LocalDate dateOfBirth,
            Gender gender,
            String address,
            String educationalQualification,
            Ref department,
            String designation,
            LocalDate dateOfJoining,
            EmploymentType employmentType,
            EmployeeStatus status,
            OnboardingStatus onboardingStatus,
            int onboardingPercent,
            Ref reportingManager,
            boolean managerVerified,
            LocalDateTime managerVerifiedAt,
            String managerVerifiedBy,
            String managerVerificationNote,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }

    public record EmployeeSummary(
            Long id,
            String employeeCode,
            String fullName,
            String email,
            String departmentName,
            String designation,
            LocalDate dateOfJoining,
            EmploymentType employmentType,
            EmployeeStatus status,
            OnboardingStatus onboardingStatus,
            int onboardingPercent) {
    }

    /** Returned once on registration: the temporary password is never stored in plain text or shown again. */
    public record RegistrationResponse(EmployeeResponse employee, String loginEmail, String temporaryPassword) {
    }

    public record HistoryEntry(Long id, String action, String fieldName, String oldValue, String newValue,
                               String changedBy, LocalDateTime changedAt) {
    }

    /** Search/filter options for the employee list. All optional. */
    public record EmployeeFilter(String q, Long departmentId, EmployeeStatus status,
                                 OnboardingStatus onboardingStatus, LocalDate joinedFrom, LocalDate joinedTo) {
    }
}
