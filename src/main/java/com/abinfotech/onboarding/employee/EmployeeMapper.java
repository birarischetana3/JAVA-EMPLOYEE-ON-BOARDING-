package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeResponse;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeSummary;
import com.abinfotech.onboarding.employee.EmployeeDtos.HistoryEntry;
import com.abinfotech.onboarding.employee.EmployeeDtos.Ref;
import com.abinfotech.onboarding.onboarding.OnboardingService;

/** Entity -> DTO conversion. Must be called inside a transaction (touches lazy relations). */
public final class EmployeeMapper {

    private EmployeeMapper() {
    }

    public static EmployeeResponse toResponse(Employee e) {
        Ref dept = e.getDepartment() == null ? null : new Ref(e.getDepartment().getId(), e.getDepartment().getName());
        Ref mgr = e.getReportingManager() == null ? null
                : new Ref(e.getReportingManager().getId(), e.getReportingManager().getEmployee().getFullName());
        return new EmployeeResponse(e.getId(), e.getEmployeeCode(), e.getFullName(), e.getEmail(), e.getContactNumber(),
                e.getDateOfBirth(), e.getGender(), e.getAddress(), e.getEducationalQualification(), dept,
                e.getDesignation(), e.getDateOfJoining(), e.getEmploymentType(), e.getStatus(), e.getOnboardingStatus(),
                OnboardingService.percentComplete(e), mgr, e.isManagerVerified(), e.getManagerVerifiedAt(),
                e.getManagerVerifiedBy(), e.getManagerVerificationNote(), e.getCreatedAt(), e.getUpdatedAt());
    }

    public static EmployeeSummary toSummary(Employee e) {
        return new EmployeeSummary(e.getId(), e.getEmployeeCode(), e.getFullName(), e.getEmail(),
                e.getDepartment() == null ? null : e.getDepartment().getName(), e.getDesignation(),
                e.getDateOfJoining(), e.getEmploymentType(), e.getStatus(), e.getOnboardingStatus(),
                OnboardingService.percentComplete(e));
    }

    public static HistoryEntry toHistory(EmployeeHistory h) {
        return new HistoryEntry(h.getId(), h.getAction(), h.getFieldName(), h.getOldValue(), h.getNewValue(),
                h.getChangedBy(), h.getCreatedAt());
    }
}
