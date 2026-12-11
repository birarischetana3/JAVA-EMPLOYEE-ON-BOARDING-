package com.abinfotech.onboarding.document.validation;

import com.abinfotech.onboarding.common.exception.InvalidFileException;
import com.abinfotech.onboarding.document.DocumentType;
import com.abinfotech.onboarding.document.FileKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Validates an upload in layers: not empty -> size limit -> safe file name -> real format from the
 * file's bytes -> format allowed for this document type -> extension agrees with the real format.
 */
@Component
public class DocumentValidator {

    private static final Logger log = LoggerFactory.getLogger(DocumentValidator.class);
    private static final int HEADER_BYTES = 16;

    private final List<FileSignatureValidator> signatureValidators;
    private final long maxBytes;

    public DocumentValidator(List<FileSignatureValidator> signatureValidators,
                             @Value("${app.storage.max-file-size-bytes:5242880}") long maxBytes) {
        this.signatureValidators = signatureValidators;
        this.maxBytes = maxBytes;
    }

    /** Result: the detected format and a cleaned-up display name. */
    public record ValidatedFile(FileKind kind, String extension, String displayName) {
    }

    public ValidatedFile validate(MultipartFile file, DocumentType type) {
        log.debug("[DEBUG][validate] entry name={} size={} clientType={} docType={}",
                file.getOriginalFilename(), file.getSize(), file.getContentType(), type);
        if (file.isEmpty()) {
            throw new InvalidFileException("File is empty");
        }
        if (file.getSize() > maxBytes) {
            throw new InvalidFileException("File is larger than " + (maxBytes / (1024 * 1024)) + " MB");
        }
        String displayName = sanitizeName(file.getOriginalFilename());
        String ext = extension(displayName)
                .orElseThrow(() -> new InvalidFileException("File name must have an extension (.pdf, .png, .jpg)"));

        FileKind detected = detect(file)
                .orElseThrow(() -> new InvalidFileException("File content is not a valid PDF, PNG or JPEG"));
        log.debug("[DEBUG][validate] detected kind={} ext={}", detected, ext);

        if (!type.getAllowedKinds().contains(detected)) {
            throw new InvalidFileException(type.getLabel() + " must be one of " + type.getAllowedKinds());
        }
        if (!detected.getExtensions().contains(ext)) {
            throw new InvalidFileException("File extension ." + ext + " does not match its content (" + detected + ")");
        }
        log.debug("[DEBUG][validate] exit ok kind={} name={}", detected, displayName);
        return new ValidatedFile(detected, ext, displayName);
    }

    /** Polymorphism: each validator knows its own format; we ask each in turn. */
    Optional<FileKind> detect(MultipartFile file) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(HEADER_BYTES);
        } catch (IOException ex) {
            throw new InvalidFileException("Could not read uploaded file");
        }
        return signatureValidators.stream()
                .filter(v -> v.matches(header))
                .map(FileSignatureValidator::kind)
                .findFirst();
    }

    /** Keeps only the base name and strips control/path characters; the result is for display only. */
    static String sanitizeName(String original) {
        if (original == null || original.isBlank()) {
            return "upload";
        }
        String base = original.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[\\p{Cntrl}<>:\"|?*]", "_").trim();
        if (base.length() > 200) {
            base = base.substring(base.length() - 200);
        }
        return base.isEmpty() ? "upload" : base;
    }

    static Optional<String> extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return Optional.empty();
        }
        return Optional.of(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
