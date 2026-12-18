package com.iskoeats.accounts;

import com.iskoeats.foods.FoodRepository;
import com.iskoeats.orders.CustomerOrder;
import com.iskoeats.orders.CustomerOrderRepository;
import com.iskoeats.orders.OrderStatus;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AccountService {
    public static final Duration DELETION_GRACE_PERIOD = Duration.ofHours(24);
    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES = List.of(
        OrderStatus.PENDING,
        OrderStatus.PREPARING,
        OrderStatus.READY
    );

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final CustomerOrderRepository orders;
    private final FoodRepository foods;

    public AccountService(
        AccountRepository accounts,
        PasswordEncoder passwordEncoder,
        CustomerOrderRepository orders,
        FoodRepository foods
    ) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.orders = orders;
        this.foods = foods;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(AccountRole role) {
        return accounts.findAllByRoleOrderByCreatedAtDesc(role)
            .stream()
            .filter(account -> account.getDeletionScheduledAt() == null)
            .map(AccountResponse::from)
            .toList();
    }

    @Transactional
    public AccountResponse create(AccountRole role, AccountCreateRequest request) {
        String email = normalizeEmail(request.email());
        if (accounts.findByEmailIgnoreCase(email).isPresent()) {
            throw new IllegalArgumentException("That email is already in use.");
        }

        String studentNumber = null;
        String stallName = null;
        String status;

        if (role == AccountRole.CUSTOMER) {
            studentNumber = requiredValue(request.studentNumber(), "Student number");
            if (accounts.existsByStudentNumberIgnoreCase(studentNumber)) {
                throw new IllegalArgumentException("That student number is already in use.");
            }
            status = "Approved";
        } else if (role == AccountRole.VENDOR) {
            stallName = requiredValue(request.stallName(), "Stall name");
            status = normalizeVendorStatus(request.status());
        } else {
            throw new IllegalArgumentException("This account type cannot be created here.");
        }

        Account account = new Account(
            request.name().trim(),
            email,
            passwordEncoder.encode(request.password()),
            role,
            studentNumber,
            stallName,
            status
        );
        return AccountResponse.from(accounts.save(account));
    }

    @Transactional
    public AccountResponse update(AccountRole role, Long id, AccountUpdateRequest request) {
        Account account = accounts.findById(id)
            .filter(existing -> existing.getRole() == role)
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));

        String email = normalizeEmail(request.email());
        accounts.findByEmailIgnoreCase(email)
            .filter(existing -> !existing.getId().equals(id))
            .ifPresent(existing -> {
                throw new IllegalArgumentException("That email is already in use.");
            });

        account.setName(request.name().trim());
        account.setEmail(email);
        if (request.password() != null && !request.password().isBlank()) {
            account.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        if (role == AccountRole.CUSTOMER) {
            String studentNumber = requiredValue(request.studentNumber(), "Student number");
            if (accounts.existsByStudentNumberIgnoreCase(studentNumber)
                && !studentNumber.equalsIgnoreCase(account.getStudentNumber())) {
                throw new IllegalArgumentException("That student number is already in use.");
            }
            account.setStudentNumber(studentNumber);
            account.setStatus("Approved");
        } else {
            account.setStallName(requiredValue(request.stallName(), "Stall name"));
            account.setStatus(normalizeVendorStatus(request.status()));
        }

        return AccountResponse.from(accounts.save(account));
    }

    @Transactional
    public void assignVendorLocation(Long id, Double mapX, Double mapY) {
        Account vendor = findVendor(id);
        ensureActive(vendor);
        if (!"verified".equals(vendor.getStatus())) {
            throw new IllegalArgumentException("Only verified vendors can be assigned to the map.");
        }
        vendor.setMapX(mapX);
        vendor.setMapY(mapY);
        accounts.save(vendor);
    }

    @Transactional
    public void removeVendorLocation(Long id) {
        Account vendor = findVendor(id);
        vendor.setMapX(null);
        vendor.setMapY(null);
        accounts.save(vendor);
    }

    @Transactional
    public AccountDeletionResponse delete(AccountRole role, Long id) {
        Account account = accounts.findByIdForUpdate(id)
            .filter(existing -> existing.getRole() == role)
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));
        if (account.getDeletionScheduledAt() != null) {
            return new AccountDeletionResponse(
                false,
                account.getDeletionScheduledAt(),
                "This account is already deactivated and scheduled for deletion."
            );
        }

        if (hasActiveOrders(account)) {
            Instant deletionScheduledAt = Instant.now().plus(DELETION_GRACE_PERIOD);
            account.setDeletionScheduledAt(deletionScheduledAt);
            accounts.save(account);
            return new AccountDeletionResponse(
                false,
                deletionScheduledAt,
                "Account access is deactivated. Existing orders can be resolved before permanent deletion."
            );
        }

        permanentlyDelete(account);
        return new AccountDeletionResponse(true, null, "Account permanently deleted.");
    }

    @Transactional
    public boolean deleteIfDue(Long accountId, Instant now) {
        Account account = accounts.findByIdForUpdate(accountId).orElse(null);
        if (account == null
            || account.getDeletionScheduledAt() == null
            || account.getDeletionScheduledAt().isAfter(now)
            || hasActiveOrders(account)
        ) {
            return false;
        }
        permanentlyDelete(account);
        return true;
    }

    private Account findVendor(Long id) {
        return accounts.findById(id)
            .filter(account -> account.getRole() == AccountRole.VENDOR)
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
    }

    private boolean hasActiveOrders(Account account) {
        if (account.getRole() == AccountRole.CUSTOMER) {
            return orders.existsByCustomer_IdAndStatusIn(account.getId(), ACTIVE_ORDER_STATUSES);
        }
        if (account.getRole() == AccountRole.VENDOR) {
            return orders.existsByVendor_IdAndStatusIn(account.getId(), ACTIVE_ORDER_STATUSES);
        }
        return false;
    }

    private void permanentlyDelete(Account account) {
        Long accountId = account.getId();
        List<CustomerOrder> linkedOrders = new ArrayList<>();
        linkedOrders.addAll(orders.findAllByCustomer_IdOrderByCreatedAtDesc(accountId));
        linkedOrders.addAll(orders.findAllByVendor_IdOrderByCreatedAtDesc(accountId));
        if (linkedOrders.stream().anyMatch(order -> ACTIVE_ORDER_STATUSES.contains(order.getStatus()))) {
            throw new IllegalStateException("An account cannot be deleted while active orders remain.");
        }
        linkedOrders.forEach(order -> order.detachAccount(accountId));
        orders.saveAll(linkedOrders);

        if (account.getRole() == AccountRole.VENDOR) {
            foods.deleteAll(foods.findAllByVendor_IdOrderByCreatedAtDesc(accountId));
        }
        accounts.delete(account);
    }

    private static void ensureActive(Account account) {
        if (account.getDeletionScheduledAt() != null) {
            throw new IllegalStateException("This account is deactivated.");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String requiredValue(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return value.trim();
    }

    private static String normalizeVendorStatus(String status) {
        if (status == null || !List.of("notverified", "verified").contains(status)) {
            throw new IllegalArgumentException("Vendor status is invalid.");
        }
        return status;
    }
}
