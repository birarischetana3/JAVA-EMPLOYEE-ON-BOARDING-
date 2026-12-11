package com.abinfotech.onboarding.auth;

/** The logged-in caller, rebuilt from the database on every request. */
public record CurrentUser(Long userId, String email, Role role, Long employeeId) {

    public boolean isHr() {
        return role == Role.HR;
    }

    public boolean isManager() {
        return role == Role.MANAGER;
    }

    public boolean isEmployee() {
        return role == Role.EMPLOYEE;
    }
}
