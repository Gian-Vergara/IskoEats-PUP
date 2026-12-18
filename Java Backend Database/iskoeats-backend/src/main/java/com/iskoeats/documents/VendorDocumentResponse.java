package com.iskoeats.documents;

import java.time.Instant;

public record VendorDocumentResponse(
    String type,
    String displayName,
    String fileName,
    String contentType,
    long sizeBytes,
    Instant uploadedAt
) {
    public static VendorDocumentResponse from(VendorDocument document) {
        return new VendorDocumentResponse(
            document.getDocumentType().pathValue(),
            document.getDocumentType().displayName(),
            document.getFileName(),
            document.getContentType(),
            document.getSizeBytes(),
            document.getUploadedAt()
        );
    }
}
