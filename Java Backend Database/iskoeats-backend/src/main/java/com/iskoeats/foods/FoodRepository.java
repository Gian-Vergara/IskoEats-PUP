package com.iskoeats.foods;

import com.iskoeats.accounts.AccountRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FoodRepository extends JpaRepository<FoodItem, Long> {
    List<FoodItem> findAllByVendor_IdOrderByCreatedAtDesc(Long vendorId);

    List<FoodItem> findAllByVendor_RoleAndVendor_StatusOrderByCreatedAtDesc(
        AccountRole role,
        String status
    );

    List<FoodItem> findAllByVendor_RoleAndVendor_StatusAndVendor_DeletionScheduledAtIsNullOrderByCreatedAtDesc(
        AccountRole role,
        String status
    );

    Optional<FoodItem> findByIdAndVendor_Id(Long id, Long vendorId);

   @Query(
    value = "SELECT * FROM food_items WHERE id = :foodId AND vendor_id = :vendorId FOR UPDATE",
    nativeQuery = true
    )
    Optional<FoodItem> findByIdAndVendorIdForUpdate(
        @Param("foodId") Long foodId,
        @Param("vendorId") Long vendorId
    );
}
