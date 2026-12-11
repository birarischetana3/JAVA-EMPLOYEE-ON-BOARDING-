package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the dynamic WHERE clause for employee search. Values are bound as parameters, never concatenated. */
public final class EmployeeSpecifications {

    private EmployeeSpecifications() {
    }

    public static Specification<Employee> matching(EmployeeFilter f) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (f.q() != null && !f.q().isBlank()) {
                String pattern = "%" + escapeLike(f.q().trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("employeeCode")), pattern, '\\'),
                        cb.like(cb.lower(root.get("email")), pattern, '\\')));
            }
            if (f.departmentId() != null) {
                predicates.add(cb.equal(root.get("department").get("id"), f.departmentId()));
            }
            if (f.status() != null) {
                predicates.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.onboardingStatus() != null) {
                predicates.add(cb.equal(root.get("onboardingStatus"), f.onboardingStatus()));
            }
            if (f.joinedFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dateOfJoining"), f.joinedFrom()));
            }
            if (f.joinedTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dateOfJoining"), f.joinedTo()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Stops a user's "%" or "_" from acting as a LIKE wildcard. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
