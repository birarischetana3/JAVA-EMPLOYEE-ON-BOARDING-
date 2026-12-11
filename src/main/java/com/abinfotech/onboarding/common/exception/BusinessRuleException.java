package com.abinfotech.onboarding.common.exception;

import org.springframework.http.HttpStatus;

/** A request that is well-formed but breaks a business rule (e.g. completing stage 6 early). */
public class BusinessRuleException extends AppException {

    public BusinessRuleException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.UNPROCESSABLE_CONTENT;
    }
}
