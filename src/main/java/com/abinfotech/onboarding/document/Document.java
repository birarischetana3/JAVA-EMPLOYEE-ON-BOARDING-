package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.common.BaseEntity;
import com.abinfotech.onboarding.employee.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * Metadata for one uploaded file. Re-uploading creates a new row, so the rows form the
 * submission history. The file itself lives on disk under a random name.
 */
@Entity
@Table(name = "documents",
        uniqueConstraints = @UniqueConstraint(name = "uk_documents_stored_name", columnNames = "stored_filename"),
        indexes = {
                @Index(name = "idx_documents_employee", columnList = "employee_id, document_type"),
                @Index(name = "idx_documents_status", columnList = "verification_status")
        })
public class Document extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false, foreignKey = @ForeignKey(name = "fk_documents_employee"))
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 30)
    private DocumentType documentType;

    /** Name the user uploaded with; shown in the UI only, never used as a path. */
    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "stored_filename", nullable = false, length = 80)
    private String storedFilename;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "uploaded_by", nullable = false, length = 150)
    private String uploadedBy;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "verified_by", length = 150)
    private String verifiedBy;

    @Column(length = 1000)
    private String remarks;

    protected Document() {
    }

    public Document(Employee employee, DocumentType documentType, String originalFilename, String storedFilename,
                    String contentType, long sizeBytes, String uploadedBy) {
        this.employee = employee;
        this.documentType = documentType;
        this.originalFilename = originalFilename;
        this.storedFilename = storedFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = LocalDateTime.now();
    }

    public void verify(VerificationStatus status, String by, String remarks) {
        this.verificationStatus = status;
        this.verifiedBy = by;
        this.verifiedAt = LocalDateTime.now();
        this.remarks = remarks;
    }

    public Employee getEmployee() { return employee; }
    public DocumentType getDocumentType() { return documentType; }
    public String getOriginalFilename() { return originalFilename; }
    public String getStoredFilename() { return storedFilename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public String getUploadedBy() { return uploadedBy; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public String getVerifiedBy() { return verifiedBy; }
    public String getRemarks() { return remarks; }
}
