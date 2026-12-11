package com.abinfotech.onboarding.common.exception;

import org.springframework.http.HttpStatus;

/** The caller is logged in but may not touch this particular record (e.g. another employee's profile). */
public class ForbiddenException extends AppException {

    public ForbiddenException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
