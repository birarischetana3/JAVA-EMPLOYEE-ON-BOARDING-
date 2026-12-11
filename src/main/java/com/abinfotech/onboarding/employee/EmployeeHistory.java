package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One row per changed field: the audit trail for employee records. */
@Entity
@Table(name = "employee_history", indexes = @Index(name = "idx_history_employee", columnList = "employee_id, created_at"))
public class EmployeeHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false, foreignKey = @ForeignKey(name = "fk_history_employee"))
    private Employee employee;

    /** CREATED, UPDATED, DEACTIVATED, REACTIVATED */
    @Column(nullable = false, length = 20)
    private String action;

    @Column(name = "field_name", length = 50)
    private String fieldName;

    @Column(name = "old_value", length = 500)
    private String oldValue;

    @Column(name = "new_value", length = 500)
    private String newValue;

    @Column(name = "changed_by", nullable = false, length = 150)
    private String changedBy;

    protected EmployeeHistory() {
    }

    public EmployeeHistory(Employee employee, String action, String fieldName, String oldValue, String newValue, String changedBy) {
        this.employee = employee;
        this.action = action;
        this.fieldName = fieldName;
        this.oldValue = truncate(oldValue);
        this.newValue = truncate(newValue);
        this.changedBy = changedBy;
    }

    private static String truncate(String v) {
        return v != null && v.length() > 500 ? v.substring(0, 500) : v;
    }

    public Employee getEmployee() { return employee; }
    public String getAction() { return action; }
    public String getFieldName() { return fieldName; }
    public String getOldValue() { return oldValue; }
    public String getNewValue() { return newValue; }
    public String getChangedBy() { return changedBy; }
}
