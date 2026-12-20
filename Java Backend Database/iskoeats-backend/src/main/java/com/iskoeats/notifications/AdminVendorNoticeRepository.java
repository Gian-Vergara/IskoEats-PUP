package com.iskoeats.notifications;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminVendorNoticeRepository extends JpaRepository<AdminVendorNotice, Long> {
    List<AdminVendorNotice> findByVendorIdAndDismissedAtIsNullAndExpiresAtAfterOrderByCreatedAtAscIdAsc(
        Long vendorId,
        Instant now
    );

    Optional<AdminVendorNotice> findByIdAndVendorId(Long id, Long vendorId);
}
