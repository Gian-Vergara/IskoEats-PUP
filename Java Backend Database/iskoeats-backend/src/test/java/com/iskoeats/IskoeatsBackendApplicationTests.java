package com.iskoeats;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountCreateRequest;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountResponse;
import com.iskoeats.accounts.AccountRole;
import com.iskoeats.accounts.AccountService;
import com.iskoeats.accounts.VendorProfileRequest;
import com.iskoeats.accounts.VendorProfileService;
import com.iskoeats.auth.AccountPrincipal;
import com.iskoeats.documents.VendorDocumentService;
import com.iskoeats.documents.VendorDocumentType;
import com.iskoeats.documents.ImageUploadValidator;
import com.iskoeats.foods.FoodRequest;
import com.iskoeats.foods.FoodRepository;
import com.iskoeats.foods.FoodResponse;
import com.iskoeats.foods.FoodService;
import com.iskoeats.foods.MenuResponse;
import com.iskoeats.foods.VendorFoodHistoryResponse;
import com.iskoeats.orders.CustomerOrderBatchRequest;
import com.iskoeats.orders.CustomerOrderResponse;
import com.iskoeats.orders.CustomerOrderService;
import com.iskoeats.orders.OrderItemRequest;
import com.iskoeats.orders.VendorOrderRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class IskoeatsBackendApplicationTests {
    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AccountService accountService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodRepository foodRepository;

    @Autowired
    private CustomerOrderService customerOrderService;

    @Autowired
    private VendorProfileService vendorProfileService;

    @Autowired
    private VendorDocumentService vendorDocumentService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void vendorProfileSettingsPersistAndGcashOnlyUpdatesPreserveThem() {
        Account vendor = accounts.save(new Account(
            "Profile Vendor",
            "stall-profile@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Profile Stall",
            "verified"
        ));

        vendorProfileService.update(vendor, new VendorProfileRequest(
            "09123456789",
            "Updated Stall",
            19,
            "Lunch and snacks",
            "7:00 AM - 7:00 PM"
        ));

        assertEquals("Updated Stall", vendorProfileService.get(vendor).stallName());
        assertEquals(19, vendorProfileService.get(vendor).stallNumber());
        assertEquals("Lunch and snacks", vendorProfileService.get(vendor).stallDescription());
        assertEquals("7:00 AM - 7:00 PM", vendorProfileService.get(vendor).openingHours());

        vendorProfileService.update(vendor, new VendorProfileRequest("09987654321"));

        assertEquals("09987654321", vendorProfileService.get(vendor).gcashNumber());
        assertEquals("Updated Stall", vendorProfileService.get(vendor).stallName());
        assertEquals(19, vendorProfileService.get(vendor).stallNumber());
        assertEquals("Lunch and snacks", vendorProfileService.get(vendor).stallDescription());
        assertEquals("7:00 AM - 7:00 PM", vendorProfileService.get(vendor).openingHours());
    }

    @Test
    void bootstrapAdminStoresOnlyPasswordHash() {
        Account admin = accounts.findByEmailIgnoreCase("admin@example.test").orElseThrow();

        assertEquals(AccountRole.ADMIN, admin.getRole());
        assertNotEquals("TestAdminPassword!2026", admin.getPasswordHash());
        assertTrue(passwordEncoder.matches("TestAdminPassword!2026", admin.getPasswordHash()));
    }

    @Test
    void creatingVendorStoresHashAndDoesNotReturnPassword() throws Exception {
        String password = "VendorPassword!2026";
        AccountResponse response = accountService.create(
            AccountRole.VENDOR,
            new AccountCreateRequest(
                "Test Vendor",
                "vendor@example.test",
                password,
                null,
                "Test Stall",
                "notverified"
            )
        );
        Account saved = accounts.findById(response.id()).orElseThrow();

        assertEquals("notverified", response.status());
        assertTrue(new AccountPrincipal(saved).isEnabled());
        saved.setStatus("verified");
        assertTrue(new AccountPrincipal(saved).isEnabled());
        assertNotEquals(password, saved.getPasswordHash());
        assertTrue(passwordEncoder.matches(password, saved.getPasswordHash()));
        assertNull(response.studentNumber());
        assertFalse(objectMapper.writeValueAsString(response).contains("password"));
    }

    @Test
    void vendorFoodsPersistAndOnlyVerifiedVendorsCanPublish() throws Exception {
        Account verifiedVendor = accounts.save(new Account(
            "Verified Vendor",
            "verified-food-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Verified Food Stall",
            "verified"
        ));
        Account unverifiedVendor = accounts.save(new Account(
            "Unverified Vendor",
            "unverified-food-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Unverified Food Stall",
            "notverified"
        ));
        assertThrows(
            IllegalArgumentException.class,
            () -> accountService.assignVendorLocation(unverifiedVendor.getId(), 15.0, 25.0)
        );
        FoodRequest request = new FoodRequest(
            "Test Sisig",
            "A test food item.",
            new BigDecimal("75.00"),
            4,
            "data:image/png;base64,AAAA",
            List.of("Soy"),
            false,
            true,
            true
        );

        FoodResponse savedFood = foodService.create(verifiedVendor, request);
        accountService.assignVendorLocation(verifiedVendor.getId(), 24.5, 63.0);
        MenuResponse publicMenu = foodService.publicMenu();

        assertEquals(verifiedVendor.getId(), savedFood.vendorId());
        assertEquals(1, foodService.listForVendor(verifiedVendor).size());
        assertEquals(
            1,
            publicMenu.foods().stream()
                .filter(item -> item.vendorId().equals(verifiedVendor.getId()))
                .count()
        );
        List<VendorFoodHistoryResponse> addedFoodHistory =
            foodService.historyForVendor(verifiedVendor.getId());
        assertEquals(1, addedFoodHistory.size());
        assertEquals("Added", addedFoodHistory.get(0).action());
        assertEquals(savedFood.name(), addedFoodHistory.get(0).foodName());
        assertFalse(objectMapper.writeValueAsString(addedFoodHistory).contains("image"));
        assertEquals(
            "Verified Food Stall",
            publicMenu.vendors().stream()
                .filter(menuVendor -> menuVendor.id().equals(verifiedVendor.getId()))
                .findFirst()
                .orElseThrow()
                .stallName()
        );
        var locatedVendor = publicMenu.vendors().stream()
            .filter(menuVendor -> menuVendor.id().equals(verifiedVendor.getId()))
            .findFirst()
            .orElseThrow();
        assertEquals(Double.valueOf(24.5), locatedVendor.mapX());
        assertEquals(Double.valueOf(63.0), locatedVendor.mapY());
        String publicMenuJson = objectMapper.writeValueAsString(publicMenu);
        assertTrue(publicMenuJson.contains("\"foods\""));
        assertFalse(publicMenuJson.contains(verifiedVendor.getName()));
        assertFalse(publicMenuJson.contains(verifiedVendor.getEmail()));
        assertThrows(
            AccessDeniedException.class,
            () -> foodService.listForVendor(unverifiedVendor)
        );

        Account otherVerifiedVendor = accounts.save(new Account(
            "Other Verified Vendor",
            "other-food-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Other Food Stall",
            "verified"
        ));
        assertTrue(foodService.publicMenu().vendors().stream()
            .anyMatch(menuVendor -> menuVendor.id().equals(otherVerifiedVendor.getId())));
        assertThrows(
            jakarta.persistence.EntityNotFoundException.class,
            () -> foodService.delete(otherVerifiedVendor, savedFood.id())
        );
        assertTrue(foodService.historyForVendor(otherVerifiedVendor.getId()).isEmpty());
        foodService.delete(verifiedVendor, savedFood.id());
        List<VendorFoodHistoryResponse> foodHistory =
            foodService.historyForVendor(verifiedVendor.getId());
        assertEquals(List.of("Removed", "Added"), foodHistory.stream()
            .map(VendorFoodHistoryResponse::action)
            .toList());
        assertEquals(List.of(savedFood.name(), savedFood.name()), foodHistory.stream()
            .map(VendorFoodHistoryResponse::foodName)
            .toList());

        FoodResponse maximumStockFood = foodService.create(verifiedVendor, new FoodRequest(
            "Max Stock Meal",
            "At the maximum stock limit.",
            new BigDecimal("1.00"),
            FoodRequest.MAX_STOCK,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        ));
        assertEquals(9999, maximumStockFood.stock());
        FoodRequest overMaximumStockRequest = new FoodRequest(
            "Over Stock Meal",
            "Above the maximum stock limit.",
            new BigDecimal("1.00"),
            FoodRequest.MAX_STOCK + 1,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> foodService.create(verifiedVendor, overMaximumStockRequest)
        );

        String oversizedImage = "data:image/png;base64,"
            + Base64.getEncoder().encodeToString(new byte[2_621_441]);
        FoodRequest oversizedRequest = new FoodRequest(
            "Oversized Image",
            "This image exceeds the vendor upload limit.",
            new BigDecimal("1.00"),
            1,
            oversizedImage,
            List.of(),
            false,
            false,
            true
        );
        assertThrows(IllegalArgumentException.class, () -> foodService.create(verifiedVendor, oversizedRequest));

        verifiedVendor.setStatus("notverified");
        accounts.save(verifiedVendor);
        assertTrue(foodService.publicMenu().foods().stream()
            .noneMatch(item -> item.vendorId().equals(verifiedVendor.getId())));
    }

    @Test
    void vendorDocumentsPersistAreScopedAndLimitedToTwoPointFiveMegabytes() {
        Account vendor = accounts.save(new Account(
            "Document Vendor",
            "document-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Document Stall",
            "notverified"
        ));
        byte[] imageBytes = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3
        };
        MockMultipartFile image = new MockMultipartFile(
            "file",
            "owner-id.png",
            "image/png",
            imageBytes
        );

        var savedDocument = vendorDocumentService.upload(
            vendor,
            VendorDocumentType.OWNER_ID,
            image
        );

        assertEquals("owner-id", savedDocument.type());
        assertEquals("owner-id.png", savedDocument.fileName());
        assertEquals(imageBytes.length, savedDocument.sizeBytes());
        assertEquals(1, vendorDocumentService.listForVendor(vendor).size());
        assertArrayEquals(
            imageBytes,
            vendorDocumentService.contentForVendor(vendor.getId(), VendorDocumentType.OWNER_ID).content()
        );

        byte[] replacementBytes = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 4, 5, 6
        };
        MockMultipartFile replacement = new MockMultipartFile(
            "file",
            "owner-id-replacement.jpg",
            "image/jpeg",
            replacementBytes
        );
        vendorDocumentService.upload(vendor, VendorDocumentType.OWNER_ID, replacement);
        assertEquals(1, vendorDocumentService.listForVendor(vendor.getId()).size());
        assertArrayEquals(
            replacementBytes,
            vendorDocumentService.contentForVendor(vendor.getId(), VendorDocumentType.OWNER_ID).content()
        );

        byte[] oversizedBytes = new byte[2_621_441];
        MockMultipartFile oversizedImage = new MockMultipartFile(
            "file",
            "oversized.png",
            "image/png",
            oversizedBytes
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> vendorDocumentService.upload(vendor, VendorDocumentType.OWNER_ID, oversizedImage)
        );

        MockMultipartFile invalidImage = new MockMultipartFile(
            "file",
            "invalid.png",
            "image/png",
            new byte[] {1, 2, 3}
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> vendorDocumentService.upload(vendor, VendorDocumentType.OWNER_ID, invalidImage)
        );

        Account customer = accounts.save(new Account(
            "Document Customer",
            "document-customer@example.test",
            "not-a-login-hash",
            AccountRole.CUSTOMER,
            "DOC-STUDENT-1",
            null,
            "Approved"
        ));
        assertThrows(
            AccessDeniedException.class,
            () -> vendorDocumentService.upload(customer, VendorDocumentType.OWNER_ID, image)
        );
    }

    @Test
    void customerOrdersPersistProofUseServerPricesAndReserveStock() {
        Account vendor = accounts.save(new Account(
            "Order Vendor",
            "order-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Order Stall",
            "verified"
        ));
        assertEquals(
            "09123456789",
            vendorProfileService.update(vendor, new VendorProfileRequest("09123456789")).gcashNumber()
        );
        assertEquals("09123456789", vendorProfileService.get(vendor).gcashNumber());
        Account customer = accounts.save(new Account(
            "Order Customer",
            "order-customer@example.test",
            "not-a-login-hash",
            AccountRole.CUSTOMER,
            "ORDER-STUDENT-1",
            null,
            "Approved"
        ));
        FoodResponse food = foodService.create(vendor, new FoodRequest(
            "Order Test Meal",
            "Server-priced test meal.",
            new BigDecimal("78.50"),
            5,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        ));
        assertEquals(
            "09123456789",
            foodService.publicMenu().vendors().stream()
                .filter(menuVendor -> menuVendor.id().equals(vendor.getId()))
                .findFirst()
                .orElseThrow()
                .gcashNumber()
        );
        byte[] proofBytes = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3
        };
        MockMultipartFile proof = new MockMultipartFile(
            "proofs",
            "gcash-proof.png",
            "image/png",
            proofBytes
        );
        CustomerOrderBatchRequest request = new CustomerOrderBatchRequest(
            LocalDateTime.now().plusHours(2),
            List.of(new VendorOrderRequest(
                vendor.getId(),
                List.of(new OrderItemRequest(food.id(), 2))
            ))
        );

        List<CustomerOrderResponse> created = customerOrderService.create(
            customer,
            request,
            List.of(proof)
        );

        assertEquals(1, created.size());
        CustomerOrderResponse savedOrder = created.get(0);
        assertEquals("PENDING", savedOrder.status());
        assertEquals("09123456789", savedOrder.gcashNumber());
        assertEquals("gcash-proof.png", savedOrder.proofFileName());
        assertEquals(new BigDecimal("78.50"), savedOrder.items().get(0).unitPrice());
        assertEquals(2, savedOrder.items().get(0).quantity());
        assertEquals(3, foodRepository.findById(food.id()).orElseThrow().getStock());
        assertEquals(1, customerOrderService.listForCustomer(customer).size());
        assertEquals(1, customerOrderService.listForVendor(vendor).size());
        assertArrayEquals(
            proofBytes,
            customerOrderService.proofForVendor(vendor, savedOrder.id()).content()
        );

        Account otherVendor = accounts.save(new Account(
            "Other Order Vendor",
            "other-order-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Other Order Stall",
            "verified"
        ));
        assertTrue(customerOrderService.listForVendor(otherVendor).isEmpty());
        assertThrows(
            jakarta.persistence.EntityNotFoundException.class,
            () -> customerOrderService.proofForVendor(otherVendor, savedOrder.id())
        );

        byte[] oversizedBytes = new byte[2_621_441];
        MockMultipartFile oversizedProof = new MockMultipartFile(
            "proofs",
            "too-large.png",
            "image/png",
            oversizedBytes
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> customerOrderService.create(customer, request, List.of(oversizedProof))
        );
        assertEquals(1, customerOrderService.listForVendor(vendor).size());
        assertEquals(3, foodRepository.findById(food.id()).orElseThrow().getStock());

        customerOrderService.advanceVendorOrder(vendor, savedOrder.id());
        CustomerOrderResponse ready = customerOrderService.advanceVendorOrder(vendor, savedOrder.id());
        assertEquals("READY", ready.status());
        assertEquals(
            "COMPLETED",
            customerOrderService.markCustomerOrderReceived(customer, savedOrder.id()).status()
        );

        CustomerOrderResponse cancellableOrder = customerOrderService.create(
            customer,
            new CustomerOrderBatchRequest(
                LocalDateTime.now().plusHours(3),
                List.of(new VendorOrderRequest(
                    vendor.getId(),
                    List.of(new OrderItemRequest(food.id(), 3))
                ))
            ),
            List.of(proof)
        ).get(0);
        assertEquals(0, foodRepository.findById(food.id()).orElseThrow().getStock());
        assertFalse(foodRepository.findById(food.id()).orElseThrow().isAvailable());
        assertEquals(
            "CANCELLED",
            customerOrderService.cancelVendorOrder(vendor, cancellableOrder.id()).status()
        );
        assertEquals(3, foodRepository.findById(food.id()).orElseThrow().getStock());
        assertTrue(foodRepository.findById(food.id()).orElseThrow().isAvailable());

        CustomerOrderResponse manuallyDisabledOrder = customerOrderService.create(
            customer,
            new CustomerOrderBatchRequest(
                LocalDateTime.now().plusHours(4),
                List.of(new VendorOrderRequest(
                    vendor.getId(),
                    List.of(new OrderItemRequest(food.id(), 3))
                ))
            ),
            List.of(proof)
        ).get(0);
        foodService.updateAvailability(vendor, food.id(), false);
        customerOrderService.cancelVendorOrder(vendor, manuallyDisabledOrder.id());
        assertEquals(3, foodRepository.findById(food.id()).orElseThrow().getStock());
        assertFalse(foodRepository.findById(food.id()).orElseThrow().isAvailable());
    }

    @Test
    void vendorOrderResetDeletesOnlyThatVendorsOrdersAndRestoresActiveReservations() {
        Account vendor = accounts.save(new Account(
            "Reset Vendor",
            "reset-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Reset Stall",
            "verified"
        ));
        vendorProfileService.update(vendor, new VendorProfileRequest("09123456789"));
        Account otherVendor = accounts.save(new Account(
            "Other Reset Vendor",
            "other-reset-vendor@example.test",
            "not-a-login-hash",
            AccountRole.VENDOR,
            null,
            "Other Reset Stall",
            "verified"
        ));
        vendorProfileService.update(otherVendor, new VendorProfileRequest("09987654321"));
        Account customer = accounts.save(new Account(
            "Reset Customer",
            "reset-customer@example.test",
            "not-a-login-hash",
            AccountRole.CUSTOMER,
            "RESET-STUDENT-1",
            null,
            "Approved"
        ));
        FoodResponse vendorFood = foodService.create(vendor, new FoodRequest(
            "Reset Test Meal",
            "Active reset stock.",
            new BigDecimal("50.00"),
            4,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        ));
        FoodResponse otherVendorFood = foodService.create(otherVendor, new FoodRequest(
            "Other Test Meal",
            "Other order stays.",
            new BigDecimal("40.00"),
            3,
            "data:image/png;base64,AAAA",
            List.of(),
            false,
            false,
            true
        ));
        MockMultipartFile proof = new MockMultipartFile(
            "proofs",
            "reset-proof.png",
            "image/png",
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3}
        );
        CustomerOrderResponse vendorOrder = customerOrderService.create(
            customer,
            new CustomerOrderBatchRequest(
                LocalDateTime.now().plusHours(1),
                List.of(new VendorOrderRequest(
                    vendor.getId(),
                    List.of(new OrderItemRequest(vendorFood.id(), 2))
                ))
            ),
            List.of(proof)
        ).get(0);
        CustomerOrderResponse otherVendorOrder = customerOrderService.create(
            customer,
            new CustomerOrderBatchRequest(
                LocalDateTime.now().plusHours(1),
                List.of(new VendorOrderRequest(
                    otherVendor.getId(),
                    List.of(new OrderItemRequest(otherVendorFood.id(), 1))
                ))
            ),
            List.of(proof)
        ).get(0);

        assertEquals(2, foodRepository.findById(vendorFood.id()).orElseThrow().getStock());
        assertEquals(2, foodRepository.findById(otherVendorFood.id()).orElseThrow().getStock());
        assertEquals("PENDING", vendorOrder.status());
        assertEquals(2, customerOrderService.listForCustomer(customer).size());

        customerOrderService.deleteAllForVendor(vendor);

        assertTrue(customerOrderService.listForVendor(vendor).isEmpty());
        assertEquals(
            List.of(otherVendorOrder.id()),
            customerOrderService.listForCustomer(customer).stream()
                .map(CustomerOrderResponse::id)
                .toList()
        );
        assertEquals(4, foodRepository.findById(vendorFood.id()).orElseThrow().getStock());
        assertEquals(2, foodRepository.findById(otherVendorFood.id()).orElseThrow().getStock());
        assertThrows(
            AccessDeniedException.class,
            () -> customerOrderService.deleteAllForVendor(customer)
        );
    }

    @Test
    void paymentProofAcceptsTheExactTwoPointFiveMebibyteLimit() {
        byte[] exactLimitBytes = new byte[2_621_440];
        byte[] pngHeader = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        };
        System.arraycopy(pngHeader, 0, exactLimitBytes, 0, pngHeader.length);
        MockMultipartFile proof = new MockMultipartFile(
            "proofs",
            "exact-limit.png",
            "image/png",
            exactLimitBytes
        );

        assertEquals(
            2_621_440,
            ImageUploadValidator.validate(proof, 2_621_440, "payment proof").content().length
        );
    }
}
