package com.abinfotech.onboarding.auth;

import com.abinfotech.onboarding.auth.AuthDtos.ChangePasswordRequest;
import com.abinfotech.onboarding.auth.AuthDtos.LoginRequest;
import com.abinfotech.onboarding.auth.AuthDtos.LoginResponse;
import com.abinfotech.onboarding.auth.AuthDtos.MeResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final CurrentUserProvider currentUser;

    public AuthController(AuthService auth, CurrentUserProvider currentUser) {
        this.auth = auth;
        this.currentUser = currentUser;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping("/me")
    public MeResponse me() {
        return auth.me(currentUser.get());
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(currentUser.get(), req);
        return ResponseEntity.noContent().build();
    }
}
