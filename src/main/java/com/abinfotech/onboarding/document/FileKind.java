package com.abinfotech.onboarding.document;

import java.util.Set;

/** File formats the system accepts, with their allowed extensions and the content type we serve them as. */
public enum FileKind {
    PDF("application/pdf", Set.of("pdf")),
    PNG("image/png", Set.of("png")),
    JPEG("image/jpeg", Set.of("jpg", "jpeg"));

    private final String contentType;
    private final Set<String> extensions;

    FileKind(String contentType, Set<String> extensions) {
        this.contentType = contentType;
        this.extensions = extensions;
    }

    public String getContentType() { return contentType; }
    public Set<String> getExtensions() { return extensions; }
}
