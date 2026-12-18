package com.iskoeats.orders;

import com.iskoeats.accounts.Account;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "customer_orders",
    indexes = {
        @Index(name = "idx_customer_orders_customer_id", columnList = "customer_id"),
        @Index(name = "idx_customer_orders_vendor_id", columnList = "vendor_id")
    }
)
public class CustomerOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Account customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Account vendor;

    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    @Column(name = "vendor_name", nullable = false, length = 120)
    private String vendorName;

    @Column(name = "gcash_number", nullable = false, length = 11)
    private String gcashNumber;

    @Column(name = "pickup_at", nullable = false)
    private LocalDateTime pickupAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "vendor_first_displayed_at")
    private Instant vendorFirstDisplayedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PENDING;

    @Column(name = "proof_file_name", nullable = false, length = 255)
    private String proofFileName;

    @Column(name = "proof_content_type", nullable = false, length = 30)
    private String proofContentType;

   @Column(name = "proof_content", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] proofContent;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CustomerOrderItem> items = new ArrayList<>();

    protected CustomerOrder() {
    }

    public CustomerOrder(
        Account customer,
        Account vendor,
        LocalDateTime pickupAt,
        String proofFileName,
        String proofContentType,
        byte[] proofContent
    ) {
        this.customer = customer;
        this.vendor = vendor;
        this.customerName = customer.getName();
        this.vendorName = vendor.getStallName();
        this.gcashNumber = vendor.getGcashNumber();
        this.pickupAt = pickupAt;
        this.proofFileName = proofFileName;
        this.proofContentType = proofContentType;
        this.proofContent = proofContent;
    }

    public void addItem(CustomerOrderItem item) {
        item.setOrder(this);
        items.add(item);
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public void detachAccount(Long accountId) {
        if (customer != null && customer.getId().equals(accountId)) {
            customer = null;
        }
        if (vendor != null && vendor.getId().equals(accountId)) {
            vendor = null;
        }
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

    public Account getCustomer() {
        return customer;
    }

    public Account getVendor() {
        return vendor;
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

    public LocalDateTime getPickupAt() {
        return pickupAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getVendorFirstDisplayedAt() {
        return vendorFirstDisplayedAt;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getProofFileName() {
        return proofFileName;
    }

    public String getProofContentType() {
        return proofContentType;
    }

    public byte[] getProofContent() {
        return proofContent.clone();
    }

    public List<CustomerOrderItem> getItems() {
        return List.copyOf(items);
    }
}
