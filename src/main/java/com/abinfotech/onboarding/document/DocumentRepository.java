package com.abinfotech.onboarding.document;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByEmployeeIdOrderByUploadedAtDescIdDesc(Long employeeId);

    long countByVerificationStatus(VerificationStatus status);

    List<Document> findTop200ByVerificationStatusOrderByUploadedAtAsc(VerificationStatus status);
}
