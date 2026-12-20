package com.iskoeats.orders;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import com.iskoeats.documents.ImageUploadValidator;
import com.iskoeats.foods.FoodItem;
import com.iskoeats.foods.FoodRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class CustomerOrderService {
    private static final long MAX_PROOF_BYTES = 2_621_440L;
    private static final Duration CUSTOMER_TERMINAL_ORDER_RETENTION = Duration.ofDays(1);
    private static final Duration VENDOR_TERMINAL_ORDER_RETENTION = Duration.ofDays(3);
    private static final List<OrderStatus> TERMINAL_ORDER_STATUSES =
        List.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED);
    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES =
        List.of(OrderStatus.PENDING, OrderStatus.PREPARING, OrderStatus.READY);

    private final CustomerOrderRepository orders;
    private final AccountRepository accounts;
    private final FoodRepository foods;

    public CustomerOrderService(
        CustomerOrderRepository orders,
        AccountRepository accounts,
        FoodRepository foods
    ) {
        this.orders = orders;
        this.accounts = accounts;
        this.foods = foods;
    }

    @Transactional
    public List<CustomerOrderResponse> create(
        Account principalAccount,
        CustomerOrderBatchRequest request,
        List<MultipartFile> proofFiles
    ) {
        Account customer = requireAccountForUpdate(principalAccount, AccountRole.CUSTOMER);
        ensureNotDeactivated(customer);
        validateBatch(request, proofFiles);
        List<ImageUploadValidator.ValidatedImage> proofs = proofFiles.stream()
            .map(file -> ImageUploadValidator.validate(file, MAX_PROOF_BYTES, "payment proof"))
            .toList();

        List<IndexedVendorOrder> indexedOrders = new ArrayList<>();
        Set<Long> vendorIds = new HashSet<>();
        for (int i = 0; i < request.orders().size(); i++) {
            VendorOrderRequest vendorOrder = request.orders().get(i);
            if (!vendorIds.add(vendorOrder.vendorId())) {
                throw new IllegalArgumentException("Only one order per vendor can be submitted at a time.");
            }
            indexedOrders.add(new IndexedVendorOrder(i, vendorOrder));
        }
        indexedOrders.sort(Comparator.comparing(indexed -> indexed.order().vendorId()));

        List<CustomerOrder> savedOrders = new ArrayList<>();
        for (IndexedVendorOrder indexedOrder : indexedOrders) {
            VendorOrderRequest vendorRequest = indexedOrder.order();
            Account vendor = findVerifiedVendor(vendorRequest.vendorId());
            if (vendor.getGcashNumber() == null || !vendor.getGcashNumber().matches("09\\d{9}")) {
                throw new IllegalArgumentException("The vendor has not configured a valid GCash number.");
            }

            CustomerOrder order = new CustomerOrder(
                customer,
                vendor,
                request.pickupAt(),
                proofs.get(indexedOrder.index()).fileName(),
                proofs.get(indexedOrder.index()).contentType(),
                proofs.get(indexedOrder.index()).content()
            );
            Set<Long> foodIds = new HashSet<>();
            List<OrderItemRequest> items = vendorRequest.items().stream()
                .sorted(Comparator.comparing(OrderItemRequest::foodId))
                .toList();
            List<FoodItem> reservedFoods = new ArrayList<>();
            for (OrderItemRequest item : items) {
                if (!foodIds.add(item.foodId())) {
                    throw new IllegalArgumentException("An order cannot contain the same food item more than once.");
                }
                FoodItem food = foods.findByIdAndVendorIdForUpdate(item.foodId(), vendor.getId())
                    .orElseThrow(() -> new IllegalArgumentException(
                        "A selected food item does not belong to this vendor."
                    ));
                try {
                    food.reserveStock(item.quantity());
                } catch (IllegalArgumentException exception) {
                    throw new StockUnavailableException(
                        vendor.getId(),
                        "The selected food is no longer available in that quantity at " +
                            vendor.getStallName() + "."
                    );
                }
                reservedFoods.add(food);
                order.addItem(new CustomerOrderItem(
                    food.getId(),
                    food.getName(),
                    food.getPrice(),
                    item.quantity()
                ));
            }
            foods.saveAll(reservedFoods);
            savedOrders.add(orders.save(order));
        }

        return savedOrders.stream().map(CustomerOrderResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerOrderResponse> listForCustomer(Account principalAccount) {
        Account customer = requireAccount(principalAccount, AccountRole.CUSTOMER);
        if (customer.getDeletionScheduledAt() != null) {
            return orders.findActiveForCustomer(customer.getId(), ACTIVE_ORDER_STATUSES)
                .stream()
                .map(CustomerOrderResponse::from)
                .toList();
        }
        Instant cutoff = Instant.now().minus(CUSTOMER_TERMINAL_ORDER_RETENTION);
        return orders.findVisibleToCustomer(customer.getId(), TERMINAL_ORDER_STATUSES, cutoff)
            .stream()
            .map(CustomerOrderResponse::from)
            .toList();
    }

    @Transactional
    public List<CustomerOrderResponse> listForVendor(Account principalAccount) {
        Account vendor = requireAccount(principalAccount, AccountRole.VENDOR);
        if (vendor.getDeletionScheduledAt() != null) {
            return orders.findActiveForVendor(vendor.getId(), ACTIVE_ORDER_STATUSES)
                .stream()
                .map(CustomerOrderResponse::from)
                .toList();
        }
        Instant now = Instant.now();
        orders.markVendorOrdersFirstDisplayed(vendor.getId(), now);
        Instant cutoff = now.minus(VENDOR_TERMINAL_ORDER_RETENTION);
        return orders.findVisibleToVendor(vendor.getId(), TERMINAL_ORDER_STATUSES, cutoff)
            .stream()
            .map(CustomerOrderResponse::from)
            .toList();
    }

    @Transactional
    public void deleteAllForVendor(Account principalAccount) {
        Account vendor = requireAccount(principalAccount, AccountRole.VENDOR);
        ensureNotDeactivated(vendor);
        List<CustomerOrder> vendorOrders =
            orders.findAllByVendor_IdOrderByCreatedAtDesc(vendor.getId());

        for (CustomerOrder order : vendorOrders) {
            if (order.getStatus() != OrderStatus.COMPLETED &&
                order.getStatus() != OrderStatus.CANCELLED
            ) {
                for (CustomerOrderItem item : order.getItems()) {
                    foods.findByIdAndVendorIdForUpdate(item.getFoodId(), vendor.getId())
                        .ifPresent(food -> {
                            food.releaseReservedStock(item.getQuantity());
                            foods.save(food);
                        });
                }
            }
        }

        orders.deleteAll(vendorOrders);
    }

    @Transactional
    public CustomerOrderResponse advanceVendorOrder(Account principalAccount, Long orderId) {
        Account vendor = requireAccount(principalAccount, AccountRole.VENDOR);
        CustomerOrder order = findVendorOrderForUpdate(vendor, orderId);
        OrderStatus nextStatus = switch (order.getStatus()) {
            case PENDING -> OrderStatus.PREPARING;
            case PREPARING -> OrderStatus.READY;
            case READY -> OrderStatus.COMPLETED;
            default -> throw new IllegalArgumentException("This order can no longer be updated.");
        };
        order.setStatus(nextStatus);
        return CustomerOrderResponse.from(orders.save(order));
    }

    @Transactional
    public CustomerOrderResponse cancelVendorOrder(Account principalAccount, Long orderId) {
        Account vendor = requireAccount(principalAccount, AccountRole.VENDOR);
        CustomerOrder order = findVendorOrderForUpdate(vendor, orderId);
        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new IllegalArgumentException("This order can no longer be cancelled.");
        }
        for (CustomerOrderItem item : order.getItems()) {
            foods.findByIdAndVendorIdForUpdate(item.getFoodId(), vendor.getId())
                .ifPresent(food -> {
                    food.releaseReservedStock(item.getQuantity());
                    foods.save(food);
                });
        }
        order.setStatus(OrderStatus.CANCELLED);
        return CustomerOrderResponse.from(orders.save(order));
    }

    @Transactional
    public CustomerOrderResponse markCustomerOrderReceived(Account principalAccount, Long orderId) {
        Account customer = requireAccount(principalAccount, AccountRole.CUSTOMER);
        CustomerOrder order = orders.findByIdAndCustomerIdForUpdate(orderId, customer.getId())
            .orElseThrow(() -> new EntityNotFoundException("Order was not found."));
        if (order.getStatus() != OrderStatus.READY) {
            throw new IllegalArgumentException("Only ready orders can be marked as received.");
        }
        order.setStatus(OrderStatus.COMPLETED);
        return CustomerOrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public OrderProofContent proofForVendor(Account principalAccount, Long orderId) {
        Account vendor = requireAccount(principalAccount, AccountRole.VENDOR);
        CustomerOrder order = findVendorOrder(vendor, orderId);
        if (vendor.getDeletionScheduledAt() != null
            && !ACTIVE_ORDER_STATUSES.contains(order.getStatus())
        ) {
            throw new EntityNotFoundException("Order was not found.");
        }
        return new OrderProofContent(
            order.getProofFileName(),
            order.getProofContentType(),
            order.getProofContent()
        );
    }

    private CustomerOrder findVendorOrder(Account vendor, Long orderId) {
        return orders.findByIdAndVendor_Id(orderId, vendor.getId())
            .orElseThrow(() -> new EntityNotFoundException("Order was not found."));
    }

    private CustomerOrder findVendorOrderForUpdate(Account vendor, Long orderId) {
        return orders.findByIdAndVendorIdForUpdate(orderId, vendor.getId())
            .orElseThrow(() -> new EntityNotFoundException("Order was not found."));
    }

    private Account findVerifiedVendor(Long vendorId) {
        Account vendor = accounts.findByIdForUpdate(vendorId)
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This vendor account is deactivated.");
        }
        if (vendor.getRole() != AccountRole.VENDOR
            || !"verified".equals(vendor.getStatus())
        ) {
            throw new IllegalArgumentException("Orders can only be placed with verified vendors.");
        }
        return vendor;
    }

    private Account requireAccountForUpdate(Account principalAccount, AccountRole expectedRole) {
        Account account = accounts.findByIdForUpdate(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));
        if (account.getRole() != expectedRole) {
            throw new AccessDeniedException("This account cannot access these orders.");
        }
        return account;
    }

    private static void ensureNotDeactivated(Account account) {
        if (account.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
    }

    private Account requireAccount(Account principalAccount, AccountRole expectedRole) {
        Account account = accounts.findById(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Account was not found."));
        if (account.getRole() != expectedRole) {
            throw new AccessDeniedException("This account cannot access these orders.");
        }
        return account;
    }

    private static void validateBatch(CustomerOrderBatchRequest request, List<MultipartFile> proofFiles) {
        if (request.pickupAt().isBefore(LocalDateTime.now().minusMinutes(1))) {
            throw new IllegalArgumentException("Pickup time cannot be in the past.");
        }
        if (proofFiles == null || proofFiles.size() != request.orders().size()) {
            throw new IllegalArgumentException("Upload one payment proof for each vendor order.");
        }
    }

    private record IndexedVendorOrder(int index, VendorOrderRequest order) {
    }
}
