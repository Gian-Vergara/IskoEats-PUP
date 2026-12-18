package com.iskoeats.reports;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "support_reports")
public class SupportReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sender_name", nullable = false, length = 120)
    private String senderName;

    @Column(name = "sender_email", nullable = false, length = 254)
    private String senderEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_role", nullable = false, length = 20)
    private AccountRole senderRole;

    @Column(name = "stall_name", length = 150)
    private String stallName;

    @Column(nullable = false, length = 100)
    private String type;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SupportReport() {
    }

    SupportReport(Account sender, String type, String message) {
        senderName = sender.getName();
        senderEmail = sender.getEmail();
        senderRole = sender.getRole();
        stallName = sender.getRole() == AccountRole.VENDOR ? sender.getStallName() : null;
        this.type = type;
        this.message = message;
    }

    @PrePersist
    void setCreatedAt() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getSenderEmail() {
        return senderEmail;
    }

    public AccountRole getSenderRole() {
        return senderRole;
    }

    public String getStallName() {
        return stallName;
    }

    public String getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
