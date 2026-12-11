package com.abinfotech.onboarding.onboarding;

import com.abinfotech.onboarding.auth.CurrentUserProvider;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.PendingItem;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.ProgressResponse;
import com.abinfotech.onboarding.onboarding.OnboardingDtos.StatusUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/onboarding")
public class OnboardingController {

    private final OnboardingService onboarding;
    private final CurrentUserProvider currentUser;

    public OnboardingController(OnboardingService onboarding, CurrentUserProvider currentUser) {
        this.onboarding = onboarding;
        this.currentUser = currentUser;
    }

    /** {id} is the employee id. HR changes stages; managers may add remarks for their department. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('HR','MANAGER')")
    public ProgressResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest req) {
        return onboarding.updateStatus(id, req, currentUser.get());
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('HR','MANAGER')")
    public List<PendingItem> pending() {
        return onboarding.pending(currentUser.get());
    }

    /** Progress view: HR, the employee's manager, or the employee themselves. */
    @GetMapping("/{id}")
    public ProgressResponse progress(@PathVariable Long id) {
        return onboarding.progress(id, currentUser.get());
    }
}
