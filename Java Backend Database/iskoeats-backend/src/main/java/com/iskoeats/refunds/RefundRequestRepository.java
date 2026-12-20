package com.iskoeats.refunds;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface RefundRequestRepository extends JpaRepository<RefundRequest, Long> {
    List<RefundRequest> findByVendorIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(
        Long vendorId,
        Instant now
    );

    boolean existsByCustomerIdAndVendorIdAndExpiresAtAfter(
        Long customerId,
        Long vendorId,
        Instant now
    );
}
