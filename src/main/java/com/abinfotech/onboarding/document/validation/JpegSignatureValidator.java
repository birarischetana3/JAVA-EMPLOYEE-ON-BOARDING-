package com.abinfotech.onboarding.document.validation;

import com.abinfotech.onboarding.document.FileKind;
import org.springframework.stereotype.Component;

/** JPEG files start with FF D8 FF. */
@Component
public class JpegSignatureValidator extends MagicBytesValidator {

    private static final byte[] SIG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    @Override
    public FileKind kind() {
        return FileKind.JPEG;
    }

    @Override
    protected byte[] signature() {
        return SIG;
    }
}
