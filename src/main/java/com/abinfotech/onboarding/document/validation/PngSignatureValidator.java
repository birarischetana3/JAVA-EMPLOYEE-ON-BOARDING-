package com.abinfotech.onboarding.document.validation;

import com.abinfotech.onboarding.document.FileKind;
import org.springframework.stereotype.Component;

/** PNG files start with 89 50 4E 47 0D 0A 1A 0A. */
@Component
public class PngSignatureValidator extends MagicBytesValidator {

    private static final byte[] SIG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    @Override
    public FileKind kind() {
        return FileKind.PNG;
    }

    @Override
    protected byte[] signature() {
        return SIG;
    }
}
