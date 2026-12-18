package com.iskoeats.foods;

import com.iskoeats.accounts.Account;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Index;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "food_items", indexes = @Index(name = "idx_food_items_vendor_id", columnList = "vendor_id"))
public class FoodItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Account vendor;

    @Column(nullable = false, length = 25)
    private String name;

    @Column(name = "food_desc", nullable = false, length = 46)
    private String desc;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private int stock;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String image;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "food_item_allergens", joinColumns = @JoinColumn(name = "food_id"))
    @OrderColumn(name = "position")
    @Column(name = "allergen", nullable = false, length = 30)
    private List<String> allergens = new ArrayList<>();

    @Column(nullable = false)
    private boolean halal;

    @Column(nullable = false)
    private boolean vegan;

    @Column(nullable = false)
    private boolean available;

    // Null marks rows created before availability was tracked separately from stock depletion.
    @Column(name = "availability_disabled_by_stock")
    private Boolean availabilityDisabledByStock;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FoodItem() {
    }

    FoodItem(Account vendor, FoodRequest request) {
        this.vendor = vendor;
        update(request);
    }

    void update(FoodRequest request) {
        this.name = request.name().trim();
        this.desc = request.desc().trim();
        this.price = request.price();
        this.stock = request.stock();
        this.image = request.image();
        this.allergens.clear();
        this.allergens.addAll(request.allergens());
        this.halal = request.halal();
        this.vegan = request.vegan();
        this.available = request.on();
        this.availabilityDisabledByStock = false;
    }

    void setAvailable(boolean available) {
        this.available = available;
        this.availabilityDisabledByStock = false;
    }

    public void reserveStock(int quantity) {
        if (!available || quantity < 1 || stock < quantity) {
            throw new IllegalArgumentException("The selected food is no longer available in that quantity.");
        }
        stock -= quantity;
        if (stock == 0) {
            available = false;
            availabilityDisabledByStock = true;
        }
    }

    public void releaseReservedStock(int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Released stock quantity must be at least one.");
        }
        stock = Math.addExact(stock, quantity);
        boolean wasUnavailableBecauseOfStock = Boolean.TRUE.equals(availabilityDisabledByStock)
            || (availabilityDisabledByStock == null && !available && stock == 0);
        if (wasUnavailableBecauseOfStock && stock > 0) {
            available = true;
            availabilityDisabledByStock = false;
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

    public Account getVendor() {
        return vendor;
    }

    public String getName() {
        return name;
    }

    public String getDesc() {
        return desc;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getStock() {
        return stock;
    }

    public String getImage() {
        return image;
    }

    public List<String> getAllergens() {
        return List.copyOf(allergens);
    }

    public boolean isHalal() {
        return halal;
    }

    public boolean isVegan() {
        return vegan;
    }

    public boolean isAvailable() {
        return available;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
