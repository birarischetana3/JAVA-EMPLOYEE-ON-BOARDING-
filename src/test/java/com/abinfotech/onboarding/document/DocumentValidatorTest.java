package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.common.exception.InvalidFileException;
import com.abinfotech.onboarding.document.validation.DocumentValidator;
import com.abinfotech.onboarding.document.validation.JpegSignatureValidator;
import com.abinfotech.onboarding.document.validation.PdfSignatureValidator;
import com.abinfotech.onboarding.document.validation.PngSignatureValidator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentValidatorTest {

    static final byte[] PDF = "%PDF-1.4\n%test".getBytes();
    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};

    private final DocumentValidator validator = new DocumentValidator(
            List.of(new PdfSignatureValidator(), new PngSignatureValidator(), new JpegSignatureValidator()), 1024);

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/octet-stream", content);
    }

    @Test
    void acceptsRealPdfResume() {
        var result = validator.validate(file("cv.pdf", PDF), DocumentType.RESUME);
        step("pdf resume -> %s", result);
        assertThat(result.kind()).isEqualTo(FileKind.PDF);
        assertThat(result.displayName()).isEqualTo("cv.pdf");
    }

    @Test
    void acceptsJpegPhotoWithJpegExtension() {
        var result = validator.validate(file("me.JPEG", JPG), DocumentType.PHOTOGRAPH);
        step("jpeg photo -> %s", result);
        assertThat(result.kind()).isEqualTo(FileKind.JPEG);
    }

    @Test
    void rejectsHtmlRenamedToPdf() {
        step("html content named .pdf must fail");
        assertThatThrownBy(() -> validator.validate(file("evil.pdf", "<html>".getBytes()), DocumentType.RESUME))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("not a valid");
    }

    @Test
    void rejectsWrongFormatForType() {
        step("png is not allowed as a resume");
        assertThatThrownBy(() -> validator.validate(file("cv.png", PNG), DocumentType.RESUME))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("Resume");
    }

    @Test
    void rejectsExtensionMismatch() {
        step("pdf bytes with .png name must fail");
        assertThatThrownBy(() -> validator.validate(file("id.png", PDF), DocumentType.IDENTITY_PROOF))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("does not match");
    }

    @Test
    void rejectsEmptyAndOversize() {
        step("empty file");
        assertThatThrownBy(() -> validator.validate(file("a.pdf", new byte[0]), DocumentType.RESUME))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("empty");
        step("file over the 1024-byte test limit");
        byte[] big = new byte[2048];
        System.arraycopy(PDF, 0, big, 0, PDF.length);
        assertThatThrownBy(() -> validator.validate(file("a.pdf", big), DocumentType.RESUME))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("larger");
    }

    @Test
    void rejectsMissingExtension() {
        assertThatThrownBy(() -> validator.validate(file("resume", PDF), DocumentType.RESUME))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("extension");
    }

    @Test
    void pathPartsAreStrippedFromDisplayName() {
        var result = validator.validate(file("../../etc/cv.pdf", PDF), DocumentType.RESUME);
        step("display name for traversal attempt: %s", result.displayName());
        assertThat(result.displayName()).isEqualTo("cv.pdf");
    }
}
