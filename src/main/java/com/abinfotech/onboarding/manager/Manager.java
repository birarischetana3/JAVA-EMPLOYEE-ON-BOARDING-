package com.abinfotech.onboarding.manager;

import com.abinfotech.onboarding.common.BaseEntity;
import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.employee.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Marks an employee as the manager of one department.
 * Unique on both columns: one manager per department, one department per manager.
 */
@Entity
@Table(name = "managers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_managers_employee", columnNames = "employee_id"),
        @UniqueConstraint(name = "uk_managers_department", columnNames = "department_id")
})
public class Manager extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false, foreignKey = @ForeignKey(name = "fk_managers_employee"))
    private Employee employee;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false, foreignKey = @ForeignKey(name = "fk_managers_department"))
    private Department department;

    @Column(length = 100)
    private String title;

    protected Manager() {
    }

    public Manager(Employee employee, Department department, String title) {
        this.employee = employee;
        this.department = department;
        this.title = title;
    }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }
    public Department getDepartment() { return department; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
}
