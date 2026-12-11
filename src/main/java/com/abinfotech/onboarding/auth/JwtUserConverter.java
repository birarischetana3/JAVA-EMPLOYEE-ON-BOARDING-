package com.abinfotech.onboarding.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Turns a validated JWT into our {@link UserAuthentication}.
 * Looks the user up in the database every time, so a deactivated account or a changed role
 * takes effect on the next request instead of waiting for the token to expire.
 */
@Component
public class JwtUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Logger log = LoggerFactory.getLogger(JwtUserConverter.class);

    private final UserRepository users;

    public JwtUserConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Object uidClaim = jwt.getClaim("uid");
        if (!(uidClaim instanceof Number uid)) {
            throw new DisabledException("Token has no user id");
        }
        User user = users.findWithEmployeeById(uid.longValue())
                .filter(User::isEnabled)
                .orElseThrow(() -> new DisabledException("Account is disabled or missing"));
        Long employeeId = user.getEmployee() == null ? null : user.getEmployee().getId();
        CurrentUser current = new CurrentUser(user.getId(), user.getEmail(), user.getRole(), employeeId);
        log.debug("[DEBUG][convert] authenticated {}", current);
        return new UserAuthentication(current);
    }
}
