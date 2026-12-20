package com.iskoeats.accounts;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VendorProfileService {
    private final AccountRepository accounts;

    public VendorProfileService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public VendorProfileResponse get(Account principalAccount) {
        Account vendor = findVendor(principalAccount);
        ensureNotDeactivated(vendor);
        return VendorProfileResponse.from(vendor);
    }

    @Transactional
    public VendorProfileResponse update(Account principalAccount, VendorProfileRequest request) {
        Account vendor = findVendor(principalAccount);
        ensureNotDeactivated(vendor);
        vendor.setGcashNumber(request.gcashNumber().trim());
        if (request.stallName() != null) {
            vendor.setStallName(request.stallName().trim());
        }
        if (request.stallNumber() != null) {
            vendor.setStallNumber(request.stallNumber());
        }
        if (request.stallDescription() != null) {
            String description = request.stallDescription().trim();
            vendor.setStallDescription(description.isEmpty() ? null : description);
        }
        if (request.openingHours() != null) {
            vendor.setOpeningHours(request.openingHours().trim());
        }
        return VendorProfileResponse.from(accounts.save(vendor));
    }

    private Account findVendor(Account principalAccount) {
        Account vendor = accounts.findById(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getRole() != AccountRole.VENDOR) {
            throw new AccessDeniedException("Only vendor accounts can access vendor profile settings.");
        }
        return vendor;
    }

    private static void ensureNotDeactivated(Account vendor) {
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
    }
}
