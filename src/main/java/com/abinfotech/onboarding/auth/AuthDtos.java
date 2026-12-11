package com.abinfotech.onboarding.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Request/response bodies for /api/auth. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 100) String password) {
    }

    public record LoginResponse(
            String token,
            String tokenType,
            Instant expiresAt,
            String email,
            Role role,
            Long employeeId,
            String displayName,
            boolean mustChangePassword) {
    }

    public record MeResponse(Long userId, String email, Role role, Long employeeId, String displayName,
                             boolean mustChangePassword, Long managedDepartmentId) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 100) String currentPassword,
            @NotBlank
            @Size(min = 8, max = 100, message = "must be 8-100 characters")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "must contain at least one letter and one digit")
            String newPassword) {
    }
}
