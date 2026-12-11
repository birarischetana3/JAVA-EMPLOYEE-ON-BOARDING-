package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.auth.CurrentUserProvider;
import com.abinfotech.onboarding.document.DocumentDtos.DocumentResponse;
import com.abinfotech.onboarding.document.DocumentDtos.PendingDocument;
import com.abinfotech.onboarding.document.DocumentDtos.VerificationRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class DocumentController {

    private final DocumentService service;
    private final CurrentUserProvider currentUser;

    public DocumentController(DocumentService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** multipart/form-data with fields "type" (e.g. RESUME) and "file". */
    @PostMapping(path = "/employees/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@PathVariable Long id, @RequestParam("type") DocumentType type,
                                   @RequestPart("file") MultipartFile file) {
        return service.upload(id, type, file, currentUser.get());
    }

    @GetMapping("/employees/{id}/documents")
    public List<DocumentResponse> list(@PathVariable Long id) {
        return service.list(id, currentUser.get());
    }

    /** Always served as an attachment with our own content type, so a browser never renders it inline as HTML. */
    @GetMapping("/documents/{docId}/download")
    public ResponseEntity<Resource> download(@PathVariable Long docId) {
        DocumentService.Download d = service.download(docId, currentUser.get());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.filename(), StandardCharsets.UTF_8).build().toString())
                .body(d.resource());
    }

    @PatchMapping("/documents/{docId}/verification")
    @PreAuthorize("hasRole('HR')")
    public DocumentResponse verify(@PathVariable Long docId, @Valid @RequestBody VerificationRequest req) {
        return service.verify(docId, req, currentUser.get());
    }

    @GetMapping("/documents/pending")
    @PreAuthorize("hasRole('HR')")
    public List<PendingDocument> pending() {
        return service.pendingVerification();
    }
}
