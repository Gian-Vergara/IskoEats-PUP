package com.iskoeats.accounts;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByEmailIgnoreCase(String email);

    @Query(value = "SELECT * FROM accounts WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    List<Account> findAllByRoleOrderByCreatedAtDesc(AccountRole role);

    List<Account> findAllByRoleAndStatusOrderByCreatedAtDesc(AccountRole role, String status);

    List<Account> findAllByRoleAndStatusAndDeletionScheduledAtIsNullOrderByCreatedAtDesc(
        AccountRole role,
        String status
    );

    List<Account> findAllByDeletionScheduledAtLessThanEqual(Instant deletionScheduledAt);

    boolean existsByStudentNumberIgnoreCase(String studentNumber);
}
