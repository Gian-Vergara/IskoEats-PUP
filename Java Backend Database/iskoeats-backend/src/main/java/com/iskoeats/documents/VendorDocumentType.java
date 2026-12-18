package com.iskoeats.documents;

import java.util.Arrays;

public enum VendorDocumentType {
    OWNER_ID("owner-id", "Valid government ID of Owner"),
    STALL_PERMIT("stall-permit", "PUP stall permit / contract"),
    HEALTH_PERMIT("health-permit", "Sanitary / health permit");

    private final String pathValue;
    private final String displayName;

    VendorDocumentType(String pathValue, String displayName) {
        this.pathValue = pathValue;
        this.displayName = displayName;
    }

    public String pathValue() {
        return pathValue;
    }

    public String displayName() {
        return displayName;
    }

    public static VendorDocumentType fromPathValue(String value) {
        return Arrays.stream(values())
            .filter(type -> type.pathValue.equals(value))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("The document type is invalid."));
    }
}
