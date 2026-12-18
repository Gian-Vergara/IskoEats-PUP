package com.iskoeats;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import com.iskoeats.reports.SupportReportRequest;
import com.iskoeats.reports.SupportReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class SupportReportServiceTests {
    @Autowired
    private AccountRepository accounts;

    @Autowired
    private SupportReportService reports;

    @Test
    void vendorReportIsQueuedWithSenderDetailsAndCanBeDeleted() {
        String email = "report-" + UUID.randomUUID().toString().substring(0, 8) + "@test.dev";
        Account vendor = accounts.save(new Account(
            "Report Vendor",
            email,
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Report Stall",
            "verified"
        ));

        var saved = reports.create(
            vendor,
            new SupportReportRequest("App bug", "The menu is not loading.")
        );

        assertEquals("Report Vendor", saved.senderName());
        assertEquals(email, saved.senderEmail());
        assertEquals("VENDOR", saved.senderRole());
        assertEquals("Report Stall", saved.stallName());
        assertEquals("The menu is not loading.", saved.message());
        assertTrue(reports.list().stream().anyMatch(report -> report.id().equals(saved.id())));

        reports.delete(saved.id());

        assertFalse(reports.list().stream().anyMatch(report -> report.id().equals(saved.id())));
    }
}
