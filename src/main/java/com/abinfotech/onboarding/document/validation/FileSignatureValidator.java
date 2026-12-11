package com.abinfotech.onboarding.document.validation;

import com.abinfotech.onboarding.document.FileKind;

/**
 * Checks whether a file's first bytes ("magic number") match a format.
 * The client-supplied Content-Type and file extension can be faked; the bytes are harder to fake.
 */
public interface FileSignatureValidator {

    FileKind kind();

    boolean matches(byte[] header);
}
