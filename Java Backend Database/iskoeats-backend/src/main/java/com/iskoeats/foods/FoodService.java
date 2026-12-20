package com.iskoeats.foods;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;
import java.util.Set;

@Service
public class FoodService {
    private static final int MAX_IMAGE_BYTES = 2_621_440;
    private static final Set<String> ALLOWED_ALLERGENS = Set.of(
        "Peanuts", "Tree nuts", "Milk", "Egg", "Wheat", "Soy", "Fish", "Shellfish",
        "Honey", "Mushroom", "Corn", "Coconut", "Chocolate"
    );

    private final FoodRepository foods;
    private final AccountRepository accounts;
    private final VendorFoodHistoryRepository foodHistory;

    public FoodService(
        FoodRepository foods,
        AccountRepository accounts,
        VendorFoodHistoryRepository foodHistory
    ) {
        this.foods = foods;
        this.accounts = accounts;
        this.foodHistory = foodHistory;
    }

    @Transactional(readOnly = true)
    public List<FoodResponse> listForVendor(Account vendor) {
        Account verifiedVendor = requireVerifiedVendor(vendor);
        return foods.findAllByVendor_IdOrderByCreatedAtDesc(verifiedVendor.getId())
            .stream()
            .map(FoodResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public MenuResponse publicMenu() {
        List<FoodItem> menuItems = foods
            .findAllByVendor_RoleAndVendor_StatusAndVendor_DeletionScheduledAtIsNullOrderByCreatedAtDesc(
                AccountRole.VENDOR,
                "verified"
            );
        List<MenuVendorResponse> menuVendors = accounts
            .findAllByRoleAndStatusAndDeletionScheduledAtIsNullOrderByCreatedAtDesc(
                AccountRole.VENDOR,
                "verified"
            )
            .stream()
            .map(vendor -> new MenuVendorResponse(
                vendor.getId(),
                vendor.getStallName(),
                vendor.getGcashNumber(),
                vendor.getMapX(),
                vendor.getMapY()
            ))
            .toList();

        return new MenuResponse(
            menuVendors,
            menuItems.stream().map(FoodResponse::from).toList()
        );
    }

    @Transactional
    public FoodResponse create(Account vendor, FoodRequest request) {
        Account verifiedVendor = requireVerifiedVendor(vendor);
        validateRequest(request);
        FoodItem food = foods.save(new FoodItem(verifiedVendor, request));
        recordFoodChange(verifiedVendor, "Added", food);
        return FoodResponse.from(food);
    }

    @Transactional
    public FoodResponse update(Account vendor, Long id, FoodRequest request) {
        Account verifiedVendor = requireVerifiedVendor(vendor);
        validateRequest(request);
        FoodItem food = findOwnedFood(verifiedVendor, id);
        food.update(request);
        return FoodResponse.from(foods.save(food));
    }

    @Transactional
    public FoodResponse updateAvailability(Account vendor, Long id, boolean available) {
        Account verifiedVendor = requireVerifiedVendor(vendor);
        FoodItem food = findOwnedFood(verifiedVendor, id);
        food.setAvailable(available);
        return FoodResponse.from(foods.save(food));
    }

    @Transactional
    public void delete(Account vendor, Long id) {
        Account verifiedVendor = requireVerifiedVendor(vendor);
        FoodItem food = findOwnedFood(verifiedVendor, id);
        recordFoodChange(verifiedVendor, "Removed", food);
        foods.delete(food);
    }

    @Transactional(readOnly = true)
    public List<VendorFoodHistoryResponse> historyForVendor(Long vendorId) {
        Account vendor = accounts.findById(vendorId)
            .filter(account -> account.getRole() == AccountRole.VENDOR)
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        return loadFoodHistory(vendor.getId());
    }

    @Transactional(readOnly = true)
    public List<VendorFoodHistoryResponse> historyForVendor(Account principalAccount) {
        Account vendor = accounts.findById(principalAccount.getId())
            .filter(account -> account.getRole() == AccountRole.VENDOR)
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
        return loadFoodHistory(vendor.getId());
    }

    private List<VendorFoodHistoryResponse> loadFoodHistory(Long vendorId) {
        return foodHistory.findAllByVendorIdOrderByCreatedAtDescIdDesc(vendorId)
            .stream()
            .map(VendorFoodHistoryResponse::from)
            .toList();
    }

    private void recordFoodChange(Account vendor, String action, FoodItem food) {
        foodHistory.save(new VendorFoodHistory(
            vendor.getId(),
            action,
            food.getName(),
            "Price: ₱" + food.getPrice() + ", stock: " + food.getStock(),
            vendor.getName(),
            vendor.getStallName()
        ));
    }

    private FoodItem findOwnedFood(Account vendor, Long id) {
        return foods.findByIdAndVendor_Id(id, vendor.getId())
            .orElseThrow(() -> new EntityNotFoundException("Food item was not found."));
    }

    private Account requireVerifiedVendor(Account principalAccount) {
        Account vendor = accounts.findById(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
        if (vendor.getRole() != AccountRole.VENDOR || !"verified".equals(vendor.getStatus())) {
            throw new AccessDeniedException("Only verified vendors can manage or publish food items.");
        }
        return vendor;
    }

    private static void validateRequest(FoodRequest request) {
        if (request.stock() < 0 || request.stock() > FoodRequest.MAX_STOCK) {
            throw new IllegalArgumentException("Stock must be between 0 and 9,999.");
        }
        if (request.allergens().stream().anyMatch(allergen -> !ALLOWED_ALLERGENS.contains(allergen))) {
            throw new IllegalArgumentException("One or more allergens are invalid.");
        }

        String imageData = request.image();
        int dataSeparator = imageData.indexOf(',');
        if (dataSeparator < 0) {
            throw new IllegalArgumentException("Food image data is invalid.");
        }

        byte[] imageBytes;
        try {
            imageBytes = Base64.getDecoder().decode(imageData.substring(dataSeparator + 1));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Food image data is invalid.", exception);
        }
        if (imageBytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Food images must be no larger than 2.5 MB.");
        }
    }
}
