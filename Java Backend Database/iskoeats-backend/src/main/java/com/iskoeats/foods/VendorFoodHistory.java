package com.iskoeats.foods;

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
    name = "vendor_food_history",
    indexes = @Index(name = "idx_vendor_food_history_vendor_created", columnList = "vendor_id, created_at")
)
public class VendorFoodHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vendor_id", nullable = false)
    private Long vendorId;

    @Column(nullable = false, length = 10)
    private String action;

    @Column(name = "food_name", nullable = false, length = 25)
    private String foodName;

    @Column(nullable = false, length = 120)
    private String detail;

    @Column(name = "vendor_name", nullable = false, length = 100)
    private String vendorName;

    @Column(name = "stall_name", nullable = false, length = 120)
    private String stallName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected VendorFoodHistory() {
    }

    public VendorFoodHistory(
        Long vendorId,
        String action,
        String foodName,
        String detail,
        String vendorName,
        String stallName
    ) {
        this.vendorId = vendorId;
        this.action = action;
        this.foodName = foodName;
        this.detail = detail;
        this.vendorName = vendorName;
        this.stallName = stallName;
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

    public String getAction() {
        return action;
    }

    public String getFoodName() {
        return foodName;
    }

    public String getDetail() {
        return detail;
    }

    public String getVendorName() {
        return vendorName;
    }

    public String getStallName() {
        return stallName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
