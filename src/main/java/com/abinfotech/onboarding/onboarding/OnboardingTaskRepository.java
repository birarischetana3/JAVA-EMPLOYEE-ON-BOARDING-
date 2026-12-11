package com.abinfotech.onboarding.onboarding;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OnboardingTaskRepository extends JpaRepository<OnboardingTask, Long> {

    List<OnboardingTask> findByEmployeeIdOrderByStageAsc(Long employeeId);

    Optional<OnboardingTask> findByEmployeeIdAndStage(Long employeeId, OnboardingStage stage);
}
