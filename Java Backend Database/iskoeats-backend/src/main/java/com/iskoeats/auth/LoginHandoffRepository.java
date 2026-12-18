package com.iskoeats.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface LoginHandoffRepository extends JpaRepository<LoginHandoff, String> {
    @Modifying
    @Transactional
    @Query("""
        update LoginHandoff handoff
        set handoff.consumedAt = :consumedAt
        where handoff.tokenHash = :tokenHash
          and handoff.targetApiHost = :targetApiHost
          and handoff.expiresAt > :now
          and handoff.consumedAt is null
        """)
    int consumeIfAvailable(
        @Param("tokenHash") String tokenHash,
        @Param("targetApiHost") String targetApiHost,
        @Param("now") Instant now,
        @Param("consumedAt") Instant consumedAt
    );

    void deleteByExpiresAtBefore(Instant now);
}
