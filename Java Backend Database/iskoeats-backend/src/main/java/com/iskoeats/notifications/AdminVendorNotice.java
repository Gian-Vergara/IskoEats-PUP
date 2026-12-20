package com.iskoeats.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(
    name = "admin_vendor_notices",
    indexes = @Index(name = "idx_admin_vendor_notices_vendor_expiry", columnList = "vendor_id, expires_at")
)
public class AdminVendorNotice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vendor_id", nullable = false)
    private Long vendorId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "dismissed_at")
    private Instant dismissedAt;

    protected AdminVendorNotice() {
    }

    AdminVendorNotice(Long vendorId, String message, Instant createdAt, Instant expiresAt) {
        this.vendorId = vendorId;
        this.message = message;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getVendorId() {
        return vendorId;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getDismissedAt() {
        return dismissedAt;
    }

    void dismiss(Instant dismissedAt) {
        if (this.dismissedAt == null) {
            this.dismissedAt = dismissedAt;
        }
    }
}
