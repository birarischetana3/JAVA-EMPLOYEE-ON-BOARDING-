package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.auth.AccessGuard;
import com.abinfotech.onboarding.auth.CurrentUser;
import com.abinfotech.onboarding.common.exception.BusinessRuleException;
import com.abinfotech.onboarding.common.exception.ResourceNotFoundException;
import com.abinfotech.onboarding.document.DocumentDtos.DocumentResponse;
import com.abinfotech.onboarding.document.DocumentDtos.PendingDocument;
import com.abinfotech.onboarding.document.DocumentDtos.VerificationRequest;
import com.abinfotech.onboarding.document.validation.DocumentValidator;
import com.abinfotech.onboarding.document.validation.DocumentValidator.ValidatedFile;
import com.abinfotech.onboarding.employee.Employee;
import com.abinfotech.onboarding.employee.EmployeeRepository;
import com.abinfotech.onboarding.employee.EmployeeStatus;
import com.abinfotech.onboarding.onboarding.OnboardingService;
import com.abinfotech.onboarding.onboarding.OnboardingStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private static final Set<DocumentType> REQUIRED = Arrays.stream(DocumentType.values())
            .filter(DocumentType::isRequired)
            .collect(Collectors.toUnmodifiableSet());

    private final DocumentRepository documents;
    private final EmployeeRepository employees;
    private final DocumentValidator validator;
    private final FileStorageService storage;
    private final OnboardingService onboarding;
    private final AccessGuard guard;

    public DocumentService(DocumentRepository documents, EmployeeRepository employees, DocumentValidator validator,
                           FileStorageService storage, OnboardingService onboarding, AccessGuard guard) {
        this.documents = documents;
        this.employees = employees;
        this.validator = validator;
        this.storage = storage;
        this.onboarding = onboarding;
        this.guard = guard;
    }

    /**
     * Validates and stores the file, saves its metadata, then re-checks onboarding stages 2 and 3.
     * If the database part fails, the file written to disk is deleted again.
     */
    @Transactional
    public DocumentResponse upload(Long employeeId, DocumentType type, MultipartFile file, CurrentUser user) {
        log.debug("[DEBUG][upload] entry employeeId={} type={} by={}", employeeId, type, user.email());
        Employee e = loadEmployee(employeeId);
        guard.requireSelfOrHr(user, e);
        if (e.getStatus() != EmployeeStatus.ACTIVE) {
            throw new BusinessRuleException("Cannot upload documents for an inactive employee");
        }
        ValidatedFile vf = validator.validate(file, type);

        String storedName;
        try {
            storedName = storage.store(file.getInputStream(), vf.extension());
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read upload", ex);
        }
        deleteFileIfRolledBack(storedName);

        Document doc = documents.save(new Document(e, type, vf.displayName(), storedName,
                vf.kind().getContentType(), file.getSize(), user.email()));
        syncDocumentStages(e, user.email());
        log.debug("[DEBUG][upload] exit docId={} stored={}", doc.getId(), storedName);
        return toResponse(doc, true);
    }

    /** Full submission history for one employee, newest first; {@code latest} flags the current file per type. */
    @Transactional(readOnly = true)
    public List<DocumentResponse> list(Long employeeId, CurrentUser user) {
        Employee e = loadEmployee(employeeId);
        guard.requireView(user, e);
        List<Document> all = documents.findByEmployeeIdOrderByUploadedAtDescIdDesc(employeeId);
        Map<DocumentType, Document> latest = latestByType(all);
        return all.stream().map(d -> toResponse(d, latest.get(d.getDocumentType()) == d)).toList();
    }

    public record Download(Resource resource, String filename, String contentType) {
    }

    @Transactional(readOnly = true)
    public Download download(Long documentId, CurrentUser user) {
        Document d = load(documentId);
        guard.requireView(user, d.getEmployee());
        log.debug("[DEBUG][download] docId={} by={}", documentId, user.email());
        return new Download(storage.load(d.getStoredFilename()), d.getOriginalFilename(), d.getContentType());
    }

    /** HR marks a document VERIFIED or REJECTED (rejection needs a reason), then stages 2/3 are re-checked. */
    @Transactional
    public DocumentResponse verify(Long documentId, VerificationRequest req, CurrentUser user) {
        log.debug("[DEBUG][verify] entry docId={} status={} by={}", documentId, req.status(), user.email());
        if (req.status() == VerificationStatus.PENDING) {
            throw new BusinessRuleException("Status must be VERIFIED or REJECTED");
        }
        if (req.status() == VerificationStatus.REJECTED && (req.remarks() == null || req.remarks().isBlank())) {
            throw new BusinessRuleException("A reason (remarks) is required when rejecting a document");
        }
        Document d = load(documentId);
        d.verify(req.status(), user.email(), req.remarks() == null ? null : req.remarks().trim());
        syncDocumentStages(d.getEmployee(), user.email());
        List<Document> all = documents.findByEmployeeIdOrderByUploadedAtDescIdDesc(d.getEmployee().getId());
        boolean isLatest = latestByType(all).get(d.getDocumentType()) == d;
        log.debug("[DEBUG][verify] exit docId={} status={}", d.getId(), d.getVerificationStatus());
        return toResponse(d, isLatest);
    }

    @Transactional(readOnly = true)
    public List<PendingDocument> pendingVerification() {
        return documents.findTop200ByVerificationStatusOrderByUploadedAtAsc(VerificationStatus.PENDING).stream()
                .map(d -> new PendingDocument(d.getId(), d.getEmployee().getId(), d.getEmployee().getEmployeeCode(),
                        d.getEmployee().getFullName(), d.getDocumentType(), d.getDocumentType().getLabel(),
                        d.getOriginalFilename(), d.getUploadedAt()))
                .toList();
    }

    /**
     * Stage 2 is done when every required type has a current (latest) file that isn't rejected.
     * Stage 3 is done when every required type's current file is verified.
     */
    void syncDocumentStages(Employee e, String by) {
        Map<DocumentType, Document> latest = latestByType(documents.findByEmployeeIdOrderByUploadedAtDescIdDesc(e.getId()));
        boolean submitted = REQUIRED.stream().allMatch(t ->
                latest.containsKey(t) && latest.get(t).getVerificationStatus() != VerificationStatus.REJECTED);
        boolean verified = REQUIRED.stream().allMatch(t ->
                latest.containsKey(t) && latest.get(t).getVerificationStatus() == VerificationStatus.VERIFIED);
        log.debug("[DEBUG][syncDocumentStages] employeeId={} latestTypes={} submitted={} verified={}",
                e.getId(), latest.keySet(), submitted, verified);
        onboarding.setStage(e, OnboardingStage.DOCUMENT_SUBMISSION, submitted, by);
        onboarding.setStage(e, OnboardingStage.DOCUMENT_VERIFICATION, verified, by);
    }

    /** Input must be sorted newest first; keeps the first (newest) document of each type. */
    static Map<DocumentType, Document> latestByType(List<Document> newestFirst) {
        Map<DocumentType, Document> latest = new EnumMap<>(DocumentType.class);
        for (Document d : newestFirst) {
            latest.putIfAbsent(d.getDocumentType(), d);
        }
        return latest;
    }

    private void deleteFileIfRolledBack(String storedName) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        log.debug("[DEBUG][upload] rollback -> deleting {}", storedName);
                        storage.deleteQuietly(storedName);
                    }
                }
            });
        }
    }

    private DocumentResponse toResponse(Document d, boolean latest) {
        return new DocumentResponse(d.getId(), d.getEmployee().getId(), d.getDocumentType(),
                d.getDocumentType().getLabel(), d.getOriginalFilename(), d.getContentType(), d.getSizeBytes(),
                d.getVerificationStatus(), d.getUploadedAt(), d.getUploadedBy(), d.getVerifiedAt(), d.getVerifiedBy(),
                d.getRemarks(), latest);
    }

    private Document load(Long id) {
        return documents.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document", id));
    }

    private Employee loadEmployee(Long id) {
        return employees.findById(id).orElseThrow(() -> new ResourceNotFoundException("Employee", id));
    }
}
