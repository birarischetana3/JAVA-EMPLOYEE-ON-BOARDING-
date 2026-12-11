package com.abinfotech.onboarding.auth;

import com.abinfotech.onboarding.auth.AuthDtos.ChangePasswordRequest;
import com.abinfotech.onboarding.auth.AuthDtos.LoginRequest;
import com.abinfotech.onboarding.auth.AuthDtos.LoginResponse;
import com.abinfotech.onboarding.auth.AuthDtos.MeResponse;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.manager.ManagerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** Hash of a random string; used so unknown emails take as long to reject as wrong passwords. */
    private final String dummyHash;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final ManagerRepository managers;

    public AuthService(UserRepository users, PasswordEncoder encoder, TokenService tokens, ManagerRepository managers) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.managers = managers;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    /**
     * Checks email + password and returns a signed token.
     * Same error message for "no such user", "wrong password" and "disabled" so attackers
     * can't tell which emails exist.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest req) {
        log.debug("[DEBUG][login] entry email={}", req.email());
        User user = users.findByEmailIgnoreCase(req.email().trim()).orElse(null);
        boolean ok = encoder.matches(req.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !ok || !user.isEnabled()) {
            log.debug("[DEBUG][login] rejected email={} found={} enabled={}", req.email(), user != null,
                    user != null && user.isEnabled());
            throw new UnauthorizedException("Invalid email or password");
        }
        TokenService.IssuedToken issued = tokens.issue(user);
        Long employeeId = user.getEmployee() == null ? null : user.getEmployee().getId();
        String name = user.getEmployee() == null ? "HR Administrator" : user.getEmployee().getFullName();
        log.debug("[DEBUG][login] exit userId={} role={}", user.getId(), user.getRole());
        return new LoginResponse(issued.token(), "Bearer", issued.expiresAt(), user.getEmail(), user.getRole(),
                employeeId, name, user.isMustChangePassword());
    }

    @Transactional(readOnly = true)
    public MeResponse me(CurrentUser current) {
        User user = users.findWithEmployeeById(current.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", current.userId()));
        String name = user.getEmployee() == null ? "HR Administrator" : user.getEmployee().getFullName();
        Long managedDept = current.employeeId() == null ? null
                : managers.findByEmployeeId(current.employeeId()).map(m -> m.getDepartment().getId()).orElse(null);
        return new MeResponse(user.getId(), user.getEmail(), user.getRole(), current.employeeId(), name,
                user.isMustChangePassword(), managedDept);
    }

    @Transactional
    public void changePassword(CurrentUser current, ChangePasswordRequest req) {
        log.debug("[DEBUG][changePassword] entry userId={}", current.userId());
        User user = users.findById(current.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", current.userId()));
        if (!encoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("Current password is incorrect");
        }
        if (req.currentPassword().equals(req.newPassword())) {
            throw new BusinessRuleException("New password must differ from the current one");
        }
        user.setPasswordHash(encoder.encode(req.newPassword()));
        user.setMustChangePassword(false);
        log.debug("[DEBUG][changePassword] exit password updated for userId={}", user.getId());
    }
}
