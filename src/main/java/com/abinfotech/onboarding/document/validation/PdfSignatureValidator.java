package com.abinfotech.onboarding.document.validation;

import com.abinfotech.onboarding.document.FileKind;
import org.springframework.stereotype.Component;

/** PDF files start with "%PDF-". */
@Component
public class PdfSignatureValidator extends MagicBytesValidator {

    private static final byte[] SIG = {0x25, 0x50, 0x44, 0x46, 0x2D};

    @Override
    public FileKind kind() {
        return FileKind.PDF;
    }

    @Override
    protected byte[] signature() {
        return SIG;
    }
}
