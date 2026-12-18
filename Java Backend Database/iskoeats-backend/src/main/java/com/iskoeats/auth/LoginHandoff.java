package com.iskoeats.auth;

import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(
    name = "login_handoffs",
    indexes = @Index(name = "idx_login_handoffs_expires_at", columnList = "expires_at")
)
public class LoginHandoff {
    @Id
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountRole role;

    @Column(name = "target_api_host", nullable = false, length = 253)
    private String targetApiHost;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LoginHandoff() {
    }

    public LoginHandoff(
        String tokenHash,
        Long accountId,
        AccountRole role,
        String targetApiHost,
        Instant expiresAt
    ) {
        this.tokenHash = tokenHash;
        this.accountId = accountId;
        this.role = role;
        this.targetApiHost = targetApiHost;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Long getAccountId() {
        return accountId;
    }

    public AccountRole getRole() {
        return role;
    }

    public String getTargetApiHost() {
        return targetApiHost;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }
}
