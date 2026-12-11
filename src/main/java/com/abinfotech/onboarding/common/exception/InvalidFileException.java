package com.abinfotech.onboarding.common.exception;

import org.springframework.http.HttpStatus;

/** Uploaded file failed type, size or content validation. */
public class InvalidFileException extends AppException {

    public InvalidFileException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
