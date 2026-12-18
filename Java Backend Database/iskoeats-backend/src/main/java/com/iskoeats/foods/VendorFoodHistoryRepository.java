package com.iskoeats.foods;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VendorFoodHistoryRepository extends JpaRepository<VendorFoodHistory, Long> {
    List<VendorFoodHistory> findAllByVendorIdOrderByCreatedAtDescIdDesc(Long vendorId);
}
