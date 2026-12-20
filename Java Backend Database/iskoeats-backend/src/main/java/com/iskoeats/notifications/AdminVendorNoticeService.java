package com.iskoeats.notifications;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class AdminVendorNoticeService {
    private static final Duration NOTICE_LIFETIME = Duration.ofDays(1);

    private final AdminVendorNoticeRepository notices;
    private final AccountRepository accounts;

    public AdminVendorNoticeService(
        AdminVendorNoticeRepository notices,
        AccountRepository accounts
    ) {
        this.notices = notices;
        this.accounts = accounts;
    }

    @Transactional
    public AdminVendorNoticeResponse sendToVendor(Long vendorId, AdminVendorNoticeRequest request) {
        Account vendor = accounts.findById(vendorId)
            .orElseThrow(() -> new EntityNotFoundException("Vendor was not found."));
        if (vendor.getRole() != AccountRole.VENDOR) {
            throw new IllegalArgumentException("Admin notices can only be sent to vendors.");
        }
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This vendor account is deactivated.");
        }

        Instant now = Instant.now();
        AdminVendorNotice notice = new AdminVendorNotice(
            vendorId,
            request.message().trim(),
            now,
            now.plus(NOTICE_LIFETIME)
        );
        return AdminVendorNoticeResponse.from(notices.save(notice));
    }

    @Transactional(readOnly = true)
    public List<AdminVendorNoticeResponse> listForVendor(Long vendorId) {
        return notices.findByVendorIdAndDismissedAtIsNullAndExpiresAtAfterOrderByCreatedAtAscIdAsc(
                vendorId,
                Instant.now()
            )
            .stream()
            .map(AdminVendorNoticeResponse::from)
            .toList();
    }

    @Transactional
    public void dismiss(Long vendorId, Long noticeId) {
        AdminVendorNotice notice = notices.findByIdAndVendorId(noticeId, vendorId)
            .orElseThrow(() -> new EntityNotFoundException("Admin notice was not found."));
        notice.dismiss(Instant.now());
    }
}
