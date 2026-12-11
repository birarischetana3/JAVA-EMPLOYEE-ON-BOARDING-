package com.abinfotech.onboarding.document;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    public record DocumentResponse(Long id, Long employeeId, DocumentType documentType, String documentLabel,
                                   String originalFilename, String contentType, long sizeBytes,
                                   VerificationStatus verificationStatus, LocalDateTime uploadedAt, String uploadedBy,
                                   LocalDateTime verifiedAt, String verifiedBy, String remarks, boolean latest) {
    }

    public record VerificationRequest(@NotNull VerificationStatus status, @Size(max = 1000) String remarks) {
    }

    /** One row in HR's "documents waiting for verification" queue. */
    public record PendingDocument(Long id, Long employeeId, String employeeCode, String employeeName,
                                  DocumentType documentType, String documentLabel, String originalFilename,
                                  LocalDateTime uploadedAt) {
    }
}
