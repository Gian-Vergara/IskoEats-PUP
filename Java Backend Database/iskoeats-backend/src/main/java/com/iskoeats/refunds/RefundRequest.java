package com.iskoeats.refunds;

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
    name = "refund_requests",
    indexes = @Index(name = "idx_refund_requests_vendor_expiry", columnList = "vendor_id, expires_at")
)
public class RefundRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "vendor_id", nullable = false)
    private Long vendorId;

    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    @Column(name = "vendor_name", nullable = false, length = 120)
    private String vendorName;

    @Column(name = "gcash_number", nullable = false, length = 11)
    private String gcashNumber;

    @Column(name = "reference_number", length = 50)
    private String referenceNumber;

    @Column(name = "gcash_name", length = 100)
    private String gcashName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected RefundRequest() {
    }

    RefundRequest(
        Long customerId,
        Long vendorId,
        String customerName,
        String vendorName,
        String gcashNumber,
        String referenceNumber,
        String gcashName,
        String message,
        Instant createdAt,
        Instant expiresAt
    ) {
        this.customerId = customerId;
        this.vendorId = vendorId;
        this.customerName = customerName;
        this.vendorName = vendorName;
        this.gcashNumber = gcashNumber;
        this.referenceNumber = referenceNumber;
        this.gcashName = gcashName;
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

    public Long getCustomerId() {
        return customerId;
    }

    public Long getVendorId() {
        return vendorId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getVendorName() {
        return vendorName;
    }

    public String getGcashNumber() {
        return gcashNumber;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public String getGcashName() {
        return gcashName;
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
}
