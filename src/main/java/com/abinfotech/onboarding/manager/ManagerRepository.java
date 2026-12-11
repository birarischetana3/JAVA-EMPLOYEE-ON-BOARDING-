package com.abinfotech.onboarding.manager;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ManagerRepository extends JpaRepository<Manager, Long> {

    Optional<Manager> findByDepartmentId(Long departmentId);

    Optional<Manager> findByEmployeeId(Long employeeId);
}
