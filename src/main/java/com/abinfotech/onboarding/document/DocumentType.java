package com.abinfotech.onboarding.document;

import java.util.Set;

/** Document categories and which real file formats each one accepts. */
public enum DocumentType {
    RESUME("Resume", true, Set.of(FileKind.PDF)),
    EDUCATIONAL_CERTIFICATE("Educational certificate", true, Set.of(FileKind.PDF, FileKind.PNG, FileKind.JPEG)),
    IDENTITY_PROOF("Identity proof", true, Set.of(FileKind.PDF, FileKind.PNG, FileKind.JPEG)),
    ADDRESS_PROOF("Address proof", true, Set.of(FileKind.PDF, FileKind.PNG, FileKind.JPEG)),
    PHOTOGRAPH("Passport-size photograph", true, Set.of(FileKind.PNG, FileKind.JPEG)),
    PREVIOUS_EMPLOYMENT("Previous employment document", false, Set.of(FileKind.PDF, FileKind.PNG, FileKind.JPEG));

    private final String label;
    /** Required documents must be submitted (and verified) to clear stages 2 and 3. */
    private final boolean required;
    private final Set<FileKind> allowedKinds;

    DocumentType(String label, boolean required, Set<FileKind> allowedKinds) {
        this.label = label;
        this.required = required;
        this.allowedKinds = allowedKinds;
    }

    public String getLabel() { return label; }
    public boolean isRequired() { return required; }
    public Set<FileKind> getAllowedKinds() { return allowedKinds; }
}
