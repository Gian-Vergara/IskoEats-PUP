package com.iskoeats.foods;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class FoodController {
    private final FoodService foods;

    public FoodController(FoodService foods) {
        this.foods = foods;
    }

    @GetMapping("/menu")
    public MenuResponse publicMenu() {
        return foods.publicMenu();
    }

    @GetMapping("/vendor/foods")
    public List<FoodResponse> vendorFoods(@AuthenticationPrincipal AccountPrincipal principal) {
        return foods.listForVendor(principal.account());
    }

    @GetMapping("/vendor/food-history")
    public List<VendorFoodHistoryResponse> vendorFoodHistory(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return foods.historyForVendor(principal.account());
    }

    @GetMapping("/admin/vendors/{vendorId}/food-history")
    public List<VendorFoodHistoryResponse> vendorFoodHistory(@PathVariable Long vendorId) {
        return foods.historyForVendor(vendorId);
    }

    @PostMapping("/vendor/foods")
    @ResponseStatus(HttpStatus.CREATED)
    public FoodResponse createFood(
        @AuthenticationPrincipal AccountPrincipal principal,
        @Valid @RequestBody FoodRequest request
    ) {
        return foods.create(principal.account(), request);
    }

    @PutMapping("/vendor/foods/{id}")
    public FoodResponse updateFood(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id,
        @Valid @RequestBody FoodRequest request
    ) {
        return foods.update(principal.account(), id, request);
    }

    @PutMapping("/vendor/foods/{id}/availability")
    public FoodResponse updateAvailability(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id,
        @Valid @RequestBody FoodAvailabilityRequest request
    ) {
        return foods.updateAvailability(principal.account(), id, request.on());
    }

    @DeleteMapping("/vendor/foods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFood(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        foods.delete(principal.account(), id);
    }
}
