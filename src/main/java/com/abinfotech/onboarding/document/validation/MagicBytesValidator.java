package com.abinfotech.onboarding.document.validation;

/** Shared logic: does the header start with a fixed byte sequence? Subclasses only supply the bytes. */
public abstract class MagicBytesValidator implements FileSignatureValidator {

    protected abstract byte[] signature();

    @Override
    public boolean matches(byte[] header) {
        byte[] sig = signature();
        if (header == null || header.length < sig.length) {
            return false;
        }
        for (int i = 0; i < sig.length; i++) {
            if (header[i] != sig[i]) {
                return false;
            }
        }
        return true;
    }
}
