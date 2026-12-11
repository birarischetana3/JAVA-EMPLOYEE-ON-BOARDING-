package com.abinfotech.onboarding.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Abstract base for all business exceptions. Each subclass decides its own HTTP status
 * (polymorphism), so the global handler needs only one method for all of them.
 */
public abstract class AppException extends RuntimeException {

    protected AppException(String message) {
        super(message);
    }

    public abstract HttpStatus getStatus();
}
