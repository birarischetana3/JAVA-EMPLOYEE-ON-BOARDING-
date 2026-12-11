package com.abinfotech.onboarding.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query("select u from User u left join fetch u.employee where u.id = :id")
    Optional<User> findWithEmployeeById(@Param("id") Long id);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByEmployeeId(Long employeeId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);
}
