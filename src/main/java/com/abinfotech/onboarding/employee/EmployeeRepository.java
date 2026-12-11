package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.onboarding.OnboardingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    Optional<Employee> findByEmployeeCode(String employeeCode);

    long countByStatus(EmployeeStatus status);

    long countByOnboardingStatusAndStatus(OnboardingStatus onboardingStatus, EmployeeStatus status);

    long countByOnboardingStatusAndOnboardingCompletedAtAfter(OnboardingStatus onboardingStatus, LocalDateTime after);

    long countByDepartmentId(Long departmentId);

    List<Employee> findTop5ByOrderByCreatedAtDesc();

    List<Employee> findByOnboardingStatusAndStatus(OnboardingStatus onboardingStatus, EmployeeStatus status, Pageable pageable);

    List<Employee> findByOnboardingStatusAndStatusAndDepartmentId(OnboardingStatus onboardingStatus, EmployeeStatus status,
                                                                  Long departmentId, Pageable pageable);

    /** Rows of [departmentName, count] for active employees; employees without a department are excluded. */
    @Query("select e.department.name, count(e) from Employee e where e.status = :status and e.department is not null group by e.department.name")
    List<Object[]> countActiveByDepartment(@Param("status") EmployeeStatus status);

    /** Rows of [departmentId, count] for active employees. */
    @Query("select e.department.id, count(e) from Employee e where e.status = :status and e.department is not null group by e.department.id")
    List<Object[]> countActiveByDepartmentId(@Param("status") EmployeeStatus status);

    @Query("select e.employmentType, count(e) from Employee e where e.status = :status group by e.employmentType")
    List<Object[]> countByEmploymentType(@Param("status") EmployeeStatus status);
}
