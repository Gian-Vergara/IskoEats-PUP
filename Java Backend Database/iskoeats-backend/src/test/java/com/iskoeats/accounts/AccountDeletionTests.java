package com.iskoeats.accounts;

import com.iskoeats.auth.AccountPrincipal;
import com.iskoeats.documents.VendorDocumentService;
import com.iskoeats.foods.FoodService;
import com.iskoeats.orders.CustomerOrder;
import com.iskoeats.orders.CustomerOrderItem;
import com.iskoeats.orders.CustomerOrderRepository;
import com.iskoeats.orders.CustomerOrderResponse;
import com.iskoeats.orders.CustomerOrderService;
import com.iskoeats.orders.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class AccountDeletionTests {
    private static final byte[] PROOF = {1, 2, 3, 4};

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AccountService accountService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerOrderService orderService;

    @Autowired
    private VendorProfileService vendorProfiles;

    @Autowired
    private VendorDocumentService vendorDocuments;

    @Autowired
    private FoodService foods;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void deletesAccountImmediatelyWhenThereAreNoActiveOrders() {
        Account customer = createAccount(AccountRole.CUSTOMER);

        AccountDeletionResponse response = accountService.delete(AccountRole.CUSTOMER, customer.getId());

        assertTrue(response.deleted());
        assertNull(response.deletionScheduledAt());
        assertFalse(accounts.existsById(customer.getId()));
    }

    @Test
    void deactivatedCustomerCanResolveActiveOrdersBeforeHistoryIsDetachedAndRetained() {
        Account customer = createAccount(AccountRole.CUSTOMER);
        Account vendor = createAccount(AccountRole.VENDOR);
        CustomerOrder activeOrder = createOrder(customer, vendor, OrderStatus.PENDING);
        CustomerOrder completedOrder = createOrder(customer, vendor, OrderStatus.COMPLETED);

        Instant requestStartedAt = Instant.now();
        AccountDeletionResponse response = accountService.delete(AccountRole.CUSTOMER, customer.getId());
        Instant requestCompletedAt = Instant.now();
        Account deactivatedCustomer = accounts.findById(customer.getId()).orElseThrow();

        assertFalse(response.deleted());
        assertNotNull(response.deletionScheduledAt());
        assertFalse(response.deletionScheduledAt().isBefore(
            requestStartedAt.plus(Duration.ofHours(24))
        ));
        assertFalse(response.deletionScheduledAt().isAfter(
            requestCompletedAt.plus(Duration.ofHours(24))
        ));
        assertFalse(new AccountPrincipal(deactivatedCustomer).isEnabled());
        assertEquals(
            List.of(activeOrder.getId()),
            orderService.listForCustomer(deactivatedCustomer).stream()
                .map(CustomerOrderResponse::id)
                .toList()
        );
        assertThrows(
            AccessDeniedException.class,
            () -> orderService.create(
                deactivatedCustomer,
                new com.iskoeats.orders.CustomerOrderBatchRequest(
                    LocalDateTime.now().plusHours(1),
                    List.of()
                ),
                List.of()
            )
        );
        assertFalse(accountService.deleteIfDue(
            customer.getId(),
            response.deletionScheduledAt().plusSeconds(1)
        ));

        orderService.advanceVendorOrder(vendor, activeOrder.getId());
        orderService.advanceVendorOrder(vendor, activeOrder.getId());
        orderService.advanceVendorOrder(vendor, activeOrder.getId());

        assertTrue(accountService.deleteIfDue(
            customer.getId(),
            response.deletionScheduledAt().plusSeconds(1)
        ));
        assertFalse(accounts.existsById(customer.getId()));

        CustomerOrder retainedActiveOrder = orders.findById(activeOrder.getId()).orElseThrow();
        CustomerOrder retainedCompletedOrder = orders.findById(completedOrder.getId()).orElseThrow();
        assertNull(retainedActiveOrder.getCustomer());
        assertNull(retainedCompletedOrder.getCustomer());
        assertEquals("Deletion Customer", retainedActiveOrder.getCustomerName());
        assertArrayEquals(PROOF, retainedActiveOrder.getProofContent());
        assertEquals(
            1,
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM customer_order_items WHERE order_id = ?",
                Integer.class,
                activeOrder.getId()
            )
        );
    }

    @Test
    void deactivatedVendorCanResolveActiveOrdersButCannotResetThem() {
        Account customer = createAccount(AccountRole.CUSTOMER);
        Account vendor = createAccount(AccountRole.VENDOR);
        CustomerOrder activeOrder = createOrder(customer, vendor, OrderStatus.PENDING);

        AccountDeletionResponse response = accountService.delete(AccountRole.VENDOR, vendor.getId());
        Account deactivatedVendor = accounts.findById(vendor.getId()).orElseThrow();

        assertFalse(response.deleted());
        assertFalse(new AccountPrincipal(deactivatedVendor).isEnabled());
        assertEquals(
            List.of(activeOrder.getId()),
            orderService.listForVendor(deactivatedVendor).stream()
                .map(CustomerOrderResponse::id)
                .toList()
        );
        assertThrows(AccessDeniedException.class, () -> orderService.deleteAllForVendor(deactivatedVendor));
        assertThrows(AccessDeniedException.class, () -> vendorProfiles.get(deactivatedVendor));
        assertThrows(AccessDeniedException.class, () -> vendorDocuments.listForVendor(deactivatedVendor));
        assertThrows(AccessDeniedException.class, () -> foods.historyForVendor(deactivatedVendor));

        orderService.advanceVendorOrder(deactivatedVendor, activeOrder.getId());
        orderService.advanceVendorOrder(deactivatedVendor, activeOrder.getId());
        orderService.advanceVendorOrder(deactivatedVendor, activeOrder.getId());

        assertTrue(accountService.deleteIfDue(
            vendor.getId(),
            response.deletionScheduledAt().plusSeconds(1)
        ));
        CustomerOrder retainedOrder = orders.findById(activeOrder.getId()).orElseThrow();
        assertNull(retainedOrder.getVendor());
        assertEquals("Deletion Stall", retainedOrder.getVendorName());
        assertArrayEquals(PROOF, retainedOrder.getProofContent());
    }

    private Account createAccount(AccountRole role) {
        String uniqueId = UUID.randomUUID().toString().substring(0, 8);
        Account account = new Account(
            "Deletion " + (role == AccountRole.CUSTOMER ? "Customer" : "Vendor"),
            (role == AccountRole.CUSTOMER ? "c-" : "v-") + uniqueId + "@test.dev",
            "not-a-login-hash",
            role,
            null,
            role == AccountRole.VENDOR ? "Deletion Stall" : null,
            role == AccountRole.VENDOR ? "verified" : "active"
        );
        if (role == AccountRole.VENDOR) {
            account.setGcashNumber("09123456789");
        }
        return accounts.saveAndFlush(account);
    }

    private CustomerOrder createOrder(Account customer, Account vendor, OrderStatus status) {
        CustomerOrder order = new CustomerOrder(
            customer,
            vendor,
            LocalDateTime.now().plusHours(1),
            "proof.png",
            "image/png",
            PROOF
        );
        order.setStatus(status);
        order.addItem(new CustomerOrderItem(1L, "Deletion Test Food", BigDecimal.TEN, 1));
        return orders.saveAndFlush(order);
    }
}
