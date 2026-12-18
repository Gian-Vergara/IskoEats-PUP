package com.iskoeats.reports;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SupportReportService {
    private final SupportReportRepository reports;
    private final AccountRepository accounts;

    public SupportReportService(SupportReportRepository reports, AccountRepository accounts) {
        this.reports = reports;
        this.accounts = accounts;
    }

    @Transactional
    public SupportReportResponse create(Account sender, SupportReportRequest request) {
        Account currentSender = accounts.findById(sender.getId())
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));
        if (currentSender.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
        if (currentSender.getRole() != AccountRole.CUSTOMER && currentSender.getRole() != AccountRole.VENDOR) {
            throw new IllegalArgumentException("Only customers and vendors can send reports.");
        }

        SupportReport report = new SupportReport(
            currentSender,
            request.type().trim(),
            request.message().trim()
        );
        return SupportReportResponse.from(reports.save(report));
    }

    @Transactional(readOnly = true)
    public List<SupportReportResponse> list() {
        return reports.findAllByOrderByCreatedAtDescIdDesc()
            .stream()
            .map(SupportReportResponse::from)
            .toList();
    }

    @Transactional
    public void delete(Long id) {
        SupportReport report = reports.findById(id)
            .orElseThrow(() -> new EntityNotFoundException("Report was not found."));
        reports.delete(report);
    }
}
