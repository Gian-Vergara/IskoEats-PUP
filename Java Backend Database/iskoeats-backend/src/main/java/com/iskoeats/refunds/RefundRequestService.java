package com.iskoeats.refunds;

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
public class RefundRequestService {
    private static final Duration REQUEST_LIFETIME = Duration.ofDays(1);

    private final RefundRequestRepository requests;
    private final AccountRepository accounts;

    public RefundRequestService(RefundRequestRepository requests, AccountRepository accounts) {
        this.requests = requests;
        this.accounts = accounts;
    }

    @Transactional
    public RefundRequestResponse create(Account principal, RefundRequestCreate request) {
        Account customer = requireAccount(principal, AccountRole.CUSTOMER);
        if (customer.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This customer account is deactivated.");
        }
        Account vendor = accounts.findById(request.vendorId())
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getRole() != AccountRole.VENDOR || !"verified".equals(vendor.getStatus())) {
            throw new IllegalArgumentException("Refund requests can only be sent to verified vendors.");
        }
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This vendor account is deactivated.");
        }

        Instant now = Instant.now();
        if (requests.existsByCustomerIdAndVendorIdAndExpiresAtAfter(customer.getId(), vendor.getId(), now)) {
            throw new IllegalArgumentException("You already have an active refund request for this stall.");
        }
        RefundRequest saved = requests.save(new RefundRequest(
            customer.getId(),
            vendor.getId(),
            customer.getName(),
            vendor.getStallName(),
            request.gcashNumber().trim(),
            request.referenceNumber().trim(),
            request.gcashName() == null || request.gcashName().isBlank()
                ? null
                : request.gcashName().trim(),
            request.message() == null ? "" : request.message().trim(),
            now,
            now.plus(REQUEST_LIFETIME)
        ));
        return RefundRequestResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<RefundRequestResponse> listForVendor(Account principal) {
        Account vendor = requireAccount(principal, AccountRole.VENDOR);
        Instant now = Instant.now();
        return requests.findByVendorIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(vendor.getId(), now)
            .stream()
            .map(RefundRequestResponse::from)
            .toList();
    }

    private Account requireAccount(Account principal, AccountRole expectedRole) {
        Account account = accounts.findById(principal.getId())
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));
        if (account.getRole() != expectedRole) {
            throw new AccessDeniedException("This account cannot access refund requests.");
        }
        return account;
    }
}
