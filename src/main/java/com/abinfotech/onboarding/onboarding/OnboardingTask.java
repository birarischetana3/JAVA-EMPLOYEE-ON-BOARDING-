package com.abinfotech.onboarding.onboarding;

import com.abinfotech.onboarding.common.BaseEntity;
import com.abinfotech.onboarding.employee.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/** One checklist row per employee per stage (6 rows per employee). */
@Entity
@Table(name = "onboarding_tasks", uniqueConstraints =
        @UniqueConstraint(name = "uk_onboarding_employee_stage", columnNames = {"employee_id", "stage"}))
public class OnboardingTask extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false, foreignKey = @ForeignKey(name = "fk_onboarding_employee"))
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OnboardingStage stage;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "completed_by", length = 150)
    private String completedBy;

    @Column(length = 1000)
    private String remarks;

    @Column(name = "remarks_by", length = 150)
    private String remarksBy;

    protected OnboardingTask() {
    }

    public OnboardingTask(Employee employee, OnboardingStage stage) {
        this.employee = employee;
        this.stage = stage;
    }

    public void markCompleted(String by) {
        this.completed = true;
        this.completedAt = LocalDateTime.now();
        this.completedBy = by;
    }

    public void reopen() {
        this.completed = false;
        this.completedAt = null;
        this.completedBy = null;
    }

    public void addRemarks(String remarks, String by) {
        this.remarks = remarks;
        this.remarksBy = by;
    }

    public Employee getEmployee() { return employee; }
    public OnboardingStage getStage() { return stage; }
    public boolean isCompleted() { return completed; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public String getCompletedBy() { return completedBy; }
    public String getRemarks() { return remarks; }
    public String getRemarksBy() { return remarksBy; }
}
