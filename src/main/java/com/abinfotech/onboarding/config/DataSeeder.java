package com.abinfotech.onboarding.config;

import com.abinfotech.onboarding.auth.Role;
import com.abinfotech.onboarding.auth.User;
import com.abinfotech.onboarding.auth.UserRepository;
import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.department.DepartmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;

/**
 * Startup data:
 * 1. The seven example departments from the assignment (only if the departments table is empty).
 * 2. The first HR admin, only when SEED_ADMIN_EMAIL and SEED_ADMIN_PASSWORD are set and no HR user exists.
 * Without an HR admin nobody could log in to register anyone, so this is the system's starting point.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    static final List<String> DEFAULT_DEPARTMENTS = List.of("Human Resources", "Software Development",
            "Data Analytics", "Marketing", "Business Development", "Finance", "Operations");

    private final DepartmentRepository departments;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final String adminEmail;
    private final String adminPassword;

    public DataSeeder(DepartmentRepository departments, UserRepository users, PasswordEncoder encoder,
                      TransactionTemplate tx,
                      @Value("${app.seed.admin-email:}") String adminEmail,
                      @Value("${app.seed.admin-password:}") String adminPassword) {
        this.departments = departments;
        this.users = users;
        this.encoder = encoder;
        this.tx = tx;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(s -> seedDepartments());
        tx.executeWithoutResult(s -> seedAdmin());
    }

    void seedDepartments() {
        if (departments.count() > 0) {
            return;
        }
        DEFAULT_DEPARTMENTS.forEach(name -> departments.save(new Department(name, name + " department")));
        log.info("[DataSeeder] created {} default departments", DEFAULT_DEPARTMENTS.size());
    }

    void seedAdmin() {
        if (users.existsByRole(Role.HR)) {
            return;
        }
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            log.warn("[DataSeeder] no HR admin exists. Set SEED_ADMIN_EMAIL and SEED_ADMIN_PASSWORD to create one.");
            return;
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        users.save(new User(email, encoder.encode(adminPassword), Role.HR, null));
        log.info("[DataSeeder] created HR admin {}", email);
    }
}
