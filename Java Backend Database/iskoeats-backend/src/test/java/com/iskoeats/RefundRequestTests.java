package com.iskoeats;

import com.iskoeats.api.ApiExceptionHandler;
import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import com.iskoeats.accounts.VendorProfileRequest;
import com.iskoeats.accounts.VendorProfileService;
import com.iskoeats.foods.FoodRequest;
import com.iskoeats.foods.FoodRepository;
import com.iskoeats.foods.FoodResponse;
import com.iskoeats.foods.FoodService;
import com.iskoeats.orders.CustomerOrderBatchRequest;
import com.iskoeats.orders.CustomerOrderService;
import com.iskoeats.orders.OrderItemRequest;
import com.iskoeats.orders.StockUnavailableException;
import com.iskoeats.orders.VendorOrderRequest;
import com.iskoeats.refunds.RefundRequestCreate;
import com.iskoeats.refunds.RefundRequestResponse;
import com.iskoeats.refunds.RefundRequestService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class RefundRequestTests {
    @Autowired
    private AccountRepository accounts;

    @Autowired
    private VendorProfileService vendorProfiles;

    @Autowired
    private FoodService foods;

    @Autowired
    private FoodRepository foodRepository;

    @Autowired
    private CustomerOrderService customerOrders;

    @Autowired
    private RefundRequestService refundRequests;

    @Autowired
    private Validator validator;

    @Test
    void referenceNumberIsRequiredInRequest() {
        RefundRequestCreate request = new RefundRequestCreate(
            1L,
            " ",
            "09123456789",
            null,
            null
        );

        assertTrue(validator.validate(request).stream()
            .anyMatch(error -> "GCash reference number is required.".equals(error.getMessage())));
    }

    @Test
    void refundRequestIsVisibleToItsVendorForOneDayAndCannotBeDuplicated() {
        Account vendor = createVendor("refund-request-vendor@example.test", "Refund Stall");
        Account customer = createCustomer("refund-customer@example.test");

        RefundRequestResponse request = refundRequests.create(customer, new RefundRequestCreate(
            vendor.getId(),
            "1234567890123456",
            "09123456789",
            "Customer GCash",
            "Food was unavailable after I paid."
        ));

        assertEquals("Refund Stall", request.vendorName());
        assertEquals("Refund Request Customer", request.customerName());
        assertEquals("1234567890123456", request.referenceNumber());
        assertEquals(request.createdAt().plus(Duration.ofDays(1)), request.expiresAt());
        assertEquals(List.of(request.id()), refundRequests.listForVendor(vendor).stream()
            .map(RefundRequestResponse::id)
            .toList());
        assertThrows(IllegalArgumentException.class, () -> refundRequests.create(
            customer,
            new RefundRequestCreate(vendor.getId(), "1234567890123456", "09123456789", null, "")
        ));
        assertThrows(AccessDeniedException.class, () -> refundRequests.listForVendor(customer));
    }

    @Test
    void unavailableCheckoutErrorIdentifiesTheVendorWithoutReservingStock() {
        Account vendor = createVendor("stock-failure-vendor@example.test", "Sold Out Stall");
        Account customer = createCustomer("stock-customer@example.test");
        FoodResponse food = foods.create(vendor, new FoodRequest(
            "Last Meal",
            "Limited stock",
            new BigDecimal("50.00"),
            1,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        ));
        MockMultipartFile proof = new MockMultipartFile(
            "proofs",
            "proof.png",
            "image/png",
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3}
        );

        StockUnavailableException error = assertThrows(StockUnavailableException.class, () ->
            customerOrders.create(
                customer,
                new CustomerOrderBatchRequest(
                    LocalDateTime.now().plusHours(1),
                    List.of(new VendorOrderRequest(
                        vendor.getId(),
                        List.of(new OrderItemRequest(food.id(), 2))
                    ))
                ),
                List.of(proof)
            )
        );

        assertEquals(vendor.getId(), error.getVendorId());
        assertTrue(error.getMessage().contains("Sold Out Stall"));
        assertEquals(1, foodRepository.findById(food.id()).orElseThrow().getStock());
    }

    @Test
    void stockFailureApiResponseIncludesTheAffectedVendor() {
        ResponseEntity<Map<String, Object>> response = new ApiExceptionHandler()
            .stockUnavailable(new StockUnavailableException(42L, "Food is unavailable."));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("stock-unavailable", response.getBody().get("code"));
        assertEquals(42L, response.getBody().get("vendorId"));
    }

    private Account createVendor(String email, String stallName) {
        Account vendor = accounts.save(new Account(
            stallName + " Owner",
            email,
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            stallName,
            "verified"
        ));
        vendorProfiles.update(vendor, new VendorProfileRequest("09123456789"));
        return vendor;
    }

    private Account createCustomer(String email) {
        return accounts.save(new Account(
            "Refund Request Customer",
            email,
            "not-a-login-hash",
            AccountRole.CUSTOMER,
            email,
            null,
            "Approved"
        ));
    }
}
