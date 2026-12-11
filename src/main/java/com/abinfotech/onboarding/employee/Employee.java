package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.common.BaseEntity;
import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.document.Document;
import com.abinfotech.onboarding.manager.Manager;
import com.abinfotech.onboarding.onboarding.OnboardingStatus;
import com.abinfotech.onboarding.onboarding.OnboardingTask;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "employees",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_employees_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_employees_code", columnNames = "employee_code")
        },
        indexes = {
                @Index(name = "idx_employees_full_name", columnList = "full_name"),
                @Index(name = "idx_employees_department", columnList = "department_id"),
                @Index(name = "idx_employees_joining", columnList = "date_of_joining"),
                @Index(name = "idx_employees_status", columnList = "status, onboarding_status")
        })
public class Employee extends BaseEntity {

    /** Human-friendly ID such as EMP-2026-0007, generated from the database primary key. */
    @Column(name = "employee_code", length = 20)
    private String employeeCode;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "contact_number", nullable = false, length = 20)
    private String contactNumber;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Gender gender;

    @Column(nullable = false, length = 500)
    private String address;

    @Column(name = "educational_qualification", nullable = false, length = 200)
    private String educationalQualification;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", foreignKey = @ForeignKey(name = "fk_employees_department"))
    private Department department;

    @Column(nullable = false, length = 100)
    private String designation;

    @Column(name = "date_of_joining", nullable = false)
    private LocalDate dateOfJoining;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 20)
    private EmploymentType employmentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmployeeStatus status = EmployeeStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "onboarding_status", nullable = false, length = 20)
    private OnboardingStatus onboardingStatus = OnboardingStatus.IN_PROGRESS;

    @Column(name = "onboarding_completed_at")
    private LocalDateTime onboardingCompletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporting_manager_id", foreignKey = @ForeignKey(name = "fk_employees_reporting_manager"))
    private Manager reportingManager;

    /** Set when the department manager confirms this employee's information (null = not confirmed). */
    @Column(name = "manager_verified_at")
    private LocalDateTime managerVerifiedAt;

    @Column(name = "manager_verified_by", length = 150)
    private String managerVerifiedBy;

    @Column(name = "manager_verification_note", length = 500)
    private String managerVerificationNote;

    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stage ASC")
    private List<OnboardingTask> onboardingTasks = new ArrayList<>();

    @OneToMany(mappedBy = "employee")
    @OrderBy("uploadedAt DESC")
    private List<Document> documents = new ArrayList<>();

    protected Employee() {
    }

    public Employee(String fullName, String email) {
        this.fullName = fullName;
        this.email = email;
    }

    /**
     * Flat copy of the auditable fields. The audit service compares two snapshots
     * (before and after an update) to write employee_history rows.
     */
    public Map<String, String> snapshot() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("fullName", fullName);
        m.put("email", email);
        m.put("contactNumber", contactNumber);
        m.put("dateOfBirth", str(dateOfBirth));
        m.put("gender", str(gender));
        m.put("address", address);
        m.put("educationalQualification", educationalQualification);
        m.put("department", department == null ? null : department.getName());
        m.put("designation", designation);
        m.put("dateOfJoining", str(dateOfJoining));
        m.put("employmentType", str(employmentType));
        m.put("status", str(status));
        m.put("reportingManager", reportingManager == null ? null : reportingManager.getEmployee().getFullName());
        m.put("managerVerified", String.valueOf(isManagerVerified()));
        return m;
    }

    public boolean isManagerVerified() {
        return managerVerifiedAt != null;
    }

    /** Records the manager's confirmation. */
    public void markManagerVerified(String by, String note) {
        this.managerVerifiedAt = LocalDateTime.now();
        this.managerVerifiedBy = by;
        this.managerVerificationNote = note;
    }

    /** Withdraws the confirmation (manager withdrew it, or the confirmed details changed). */
    public void clearManagerVerification() {
        this.managerVerifiedAt = null;
        this.managerVerifiedBy = null;
        this.managerVerificationNote = null;
    }

    public LocalDateTime getManagerVerifiedAt() { return managerVerifiedAt; }
    public String getManagerVerifiedBy() { return managerVerifiedBy; }
    public String getManagerVerificationNote() { return managerVerificationNote; }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getContactNumber() { return contactNumber; }
    public void setContactNumber(String contactNumber) { this.contactNumber = contactNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public Gender getGender() { return gender; }
    public void setGender(Gender gender) { this.gender = gender; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getEducationalQualification() { return educationalQualification; }
    public void setEducationalQualification(String q) { this.educationalQualification = q; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public LocalDate getDateOfJoining() { return dateOfJoining; }
    public void setDateOfJoining(LocalDate dateOfJoining) { this.dateOfJoining = dateOfJoining; }
    public EmploymentType getEmploymentType() { return employmentType; }
    public void setEmploymentType(EmploymentType employmentType) { this.employmentType = employmentType; }
    public EmployeeStatus getStatus() { return status; }
    public void setStatus(EmployeeStatus status) { this.status = status; }
    public OnboardingStatus getOnboardingStatus() { return onboardingStatus; }
    public void setOnboardingStatus(OnboardingStatus onboardingStatus) { this.onboardingStatus = onboardingStatus; }
    public LocalDateTime getOnboardingCompletedAt() { return onboardingCompletedAt; }
    public void setOnboardingCompletedAt(LocalDateTime t) { this.onboardingCompletedAt = t; }
    public Manager getReportingManager() { return reportingManager; }
    public void setReportingManager(Manager reportingManager) { this.reportingManager = reportingManager; }
    public List<OnboardingTask> getOnboardingTasks() { return onboardingTasks; }
    public List<Document> getDocuments() { return documents; }
}
