package com.iskoeats.orders;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class OrderRetentionTests {
    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerOrderService orderService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void customerHistoryHidesTerminalOrdersAfterOneDayButKeepsActiveOrders() {
        Account customer = createAccount(AccountRole.CUSTOMER);
        Account vendor = createAccount(AccountRole.VENDOR);
        CustomerOrder expired = createOrder(customer, vendor, OrderStatus.COMPLETED);
        CustomerOrder active = createOrder(customer, vendor, OrderStatus.PENDING);
        CustomerOrder recent = createOrder(customer, vendor, OrderStatus.CANCELLED);
        Instant now = Instant.now();

        setCreatedAt(expired.getId(), now.minusSeconds(25 * 60 * 60));
        setCreatedAt(active.getId(), now.minusSeconds(25 * 60 * 60));
        setCreatedAt(recent.getId(), now.minusSeconds(23 * 60 * 60));

        Set<Long> visibleIds = orderService.listForCustomer(customer).stream()
            .map(CustomerOrderResponse::id)
            .collect(Collectors.toSet());

        assertFalse(visibleIds.contains(expired.getId()));
        assertTrue(visibleIds.contains(active.getId()));
        assertTrue(visibleIds.contains(recent.getId()));
        assertTrue(orders.existsById(expired.getId()));
    }

    @Test
    void vendorQueueKeepsFirstDisplayTimeAndHidesOnlyExpiredTerminalOrders() {
        Account customer = createAccount(AccountRole.CUSTOMER);
        Account vendor = createAccount(AccountRole.VENDOR);
        CustomerOrder terminal = createOrder(customer, vendor, OrderStatus.COMPLETED);
        CustomerOrder active = createOrder(customer, vendor, OrderStatus.PREPARING);

        assertEquals(2, orderService.listForVendor(vendor).size());
        Instant firstDisplayedAt = orders.findById(terminal.getId())
            .orElseThrow()
            .getVendorFirstDisplayedAt();
        assertNotNull(firstDisplayedAt);

        orderService.listForVendor(vendor);
        assertEquals(
            firstDisplayedAt,
            orders.findById(terminal.getId()).orElseThrow().getVendorFirstDisplayedAt()
        );

        Instant expiredAt = Instant.now().minusSeconds(4 * 24 * 60 * 60)
            .truncatedTo(ChronoUnit.MICROS);
        setVendorFirstDisplayedAt(terminal.getId(), expiredAt);
        setVendorFirstDisplayedAt(active.getId(), expiredAt);

        Set<Long> visibleIds = orderService.listForVendor(vendor).stream()
            .map(CustomerOrderResponse::id)
            .collect(Collectors.toSet());

        assertFalse(visibleIds.contains(terminal.getId()));
        assertTrue(visibleIds.contains(active.getId()));
        assertTrue(orders.existsById(terminal.getId()));
        assertEquals(
            expiredAt,
            orders.findById(terminal.getId()).orElseThrow().getVendorFirstDisplayedAt()
        );
    }

    private Account createAccount(AccountRole role) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        Account account = new Account(
            role == AccountRole.VENDOR ? "Retention Vendor" : "Retention Customer",
            role.name().toLowerCase() + "-" + id + "@test.dev",
            "not-a-login-hash",
            role,
            null,
            role == AccountRole.VENDOR ? "Retention Stall" : null,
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
            new byte[] {1}
        );
        order.setStatus(status);
        order.addItem(new CustomerOrderItem(1L, "Retention Test", BigDecimal.ONE, 1));
        return orders.saveAndFlush(order);
    }

    private void setCreatedAt(Long orderId, Instant createdAt) {
        jdbc.update(
            "UPDATE customer_orders SET created_at = ? WHERE id = ?",
            Timestamp.from(createdAt),
            orderId
        );
    }

    private void setVendorFirstDisplayedAt(Long orderId, Instant displayedAt) {
        jdbc.update(
            "UPDATE customer_orders SET vendor_first_displayed_at = ? WHERE id = ?",
            Timestamp.from(displayedAt),
            orderId
        );
    }
}
