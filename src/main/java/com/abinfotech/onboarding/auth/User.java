package com.abinfotech.onboarding.auth;

import com.abinfotech.onboarding.common.BaseEntity;
import com.abinfotech.onboarding.employee.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Login account. HR admins have no employee link; managers and employees do. */
@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(name = "uk_users_email", columnNames = "email"),
        @UniqueConstraint(name = "uk_users_employee", columnNames = "employee_id")
})
public class User extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String email;

    /** BCrypt hash, never the raw password. */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean enabled = true;

    /** True while the user still has the temporary password HR gave them. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", foreignKey = @jakarta.persistence.ForeignKey(name = "fk_users_employee"))
    private Employee employee;

    protected User() {
    }

    public User(String email, String passwordHash, Role role, Employee employee) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.employee = employee;
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(boolean mustChangePassword) { this.mustChangePassword = mustChangePassword; }
    public Employee getEmployee() { return employee; }
}
