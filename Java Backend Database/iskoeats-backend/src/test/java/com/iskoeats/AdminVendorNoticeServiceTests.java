package com.iskoeats;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import com.iskoeats.notifications.AdminVendorNoticeRepository;
import com.iskoeats.notifications.AdminVendorNoticeRequest;
import com.iskoeats.notifications.AdminVendorNoticeService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class AdminVendorNoticeServiceTests {
    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AdminVendorNoticeRepository notices;

    @Autowired
    private AdminVendorNoticeService noticeService;

    @Test
    void vendorNoticeExpiresAfterOneDayAndDismissalPersists() {
        Account vendor = createAccount(AccountRole.VENDOR);
        Account otherVendor = createAccount(AccountRole.VENDOR);

        var saved = noticeService.sendToVendor(
            vendor.getId(),
            new AdminVendorNoticeRequest("Please submit your documents.")
        );

        assertEquals("Please submit your documents.", saved.message());
        assertEquals(Duration.ofDays(1), Duration.between(saved.createdAt(), saved.expiresAt()));
        assertEquals(1, noticeService.listForVendor(vendor.getId()).size());
        assertTrue(notices.findByVendorIdAndDismissedAtIsNullAndExpiresAtAfterOrderByCreatedAtAscIdAsc(
            vendor.getId(),
            saved.expiresAt().plusSeconds(1)
        ).isEmpty());

        assertThrows(
            EntityNotFoundException.class,
            () -> noticeService.dismiss(otherVendor.getId(), saved.id())
        );
        assertEquals(1, noticeService.listForVendor(vendor.getId()).size());

        noticeService.dismiss(vendor.getId(), saved.id());
        assertTrue(noticeService.listForVendor(vendor.getId()).isEmpty());
        assertTrue(notices.findByIdAndVendorId(saved.id(), vendor.getId())
            .orElseThrow().getDismissedAt() != null);
    }

    @Test
    void onlyVendorsCanReceiveAdminNotices() {
        Account customer = createAccount(AccountRole.CUSTOMER);

        assertThrows(
            IllegalArgumentException.class,
            () -> noticeService.sendToVendor(
                customer.getId(),
                new AdminVendorNoticeRequest("This should not be sent.")
            )
        );
    }

    private Account createAccount(AccountRole role) {
        String email = "notice-" + UUID.randomUUID().toString().substring(0, 8) + "@test.dev";
        return accounts.save(new Account(
            "Notice Test",
            email,
            "not-a-login-hash",
            role,
            null,
            role == AccountRole.VENDOR ? "Notice Stall" : null,
            role == AccountRole.VENDOR ? "verified" : "Approved"
        ));
    }
}
