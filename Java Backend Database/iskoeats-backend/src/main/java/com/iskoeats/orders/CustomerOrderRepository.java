package com.iskoeats.orders;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {
    List<CustomerOrder> findAllByCustomer_IdOrderByCreatedAtDesc(Long customerId);

    List<CustomerOrder> findAllByVendor_IdOrderByCreatedAtDesc(Long vendorId);

    boolean existsByCustomer_IdAndStatusIn(Long customerId, List<OrderStatus> statuses);

    boolean existsByVendor_IdAndStatusIn(Long vendorId, List<OrderStatus> statuses);

    @Query("""
        select customerOrder from CustomerOrder customerOrder
        where customerOrder.customer.id = :customerId
          and customerOrder.status in :activeStatuses
        order by customerOrder.createdAt desc
        """)
    List<CustomerOrder> findActiveForCustomer(
        @Param("customerId") Long customerId,
        @Param("activeStatuses") List<OrderStatus> activeStatuses
    );

    @Query("""
        select customerOrder from CustomerOrder customerOrder
        where customerOrder.vendor.id = :vendorId
          and customerOrder.status in :activeStatuses
        order by customerOrder.createdAt desc
        """)
    List<CustomerOrder> findActiveForVendor(
        @Param("vendorId") Long vendorId,
        @Param("activeStatuses") List<OrderStatus> activeStatuses
    );

    @Query("""
        select customerOrder from CustomerOrder customerOrder
        where customerOrder.customer.id = :customerId
          and (
            customerOrder.status not in :terminalStatuses
            or customerOrder.createdAt > :cutoff
          )
        order by customerOrder.createdAt desc
        """)
    List<CustomerOrder> findVisibleToCustomer(
        @Param("customerId") Long customerId,
        @Param("terminalStatuses") List<OrderStatus> terminalStatuses,
        @Param("cutoff") Instant cutoff
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("""
        update CustomerOrder customerOrder
        set customerOrder.vendorFirstDisplayedAt = :displayedAt
        where customerOrder.vendor.id = :vendorId
          and customerOrder.vendorFirstDisplayedAt is null
        """)
    int markVendorOrdersFirstDisplayed(
        @Param("vendorId") Long vendorId,
        @Param("displayedAt") Instant displayedAt
    );

    @Query("""
        select customerOrder from CustomerOrder customerOrder
        where customerOrder.vendor.id = :vendorId
          and (
            customerOrder.status not in :terminalStatuses
            or customerOrder.vendorFirstDisplayedAt is null
            or customerOrder.vendorFirstDisplayedAt > :cutoff
          )
        order by customerOrder.createdAt desc
        """)
    List<CustomerOrder> findVisibleToVendor(
        @Param("vendorId") Long vendorId,
        @Param("terminalStatuses") List<OrderStatus> terminalStatuses,
        @Param("cutoff") Instant cutoff
    );

    Optional<CustomerOrder> findByIdAndCustomer_Id(Long id, Long customerId);

    Optional<CustomerOrder> findByIdAndVendor_Id(Long id, Long vendorId);

   @Query(
    value = "SELECT * FROM customer_orders WHERE id = :orderId AND vendor_id = :vendorId FOR UPDATE",
    nativeQuery = true
    )
    Optional<CustomerOrder> findByIdAndVendorIdForUpdate(
        @Param("orderId") Long orderId,
        @Param("vendorId") Long vendorId
    );

    @Query(
        value = "SELECT * FROM customer_orders WHERE id = :orderId AND customer_id = :customerId FOR UPDATE",
        nativeQuery = true
    )
    Optional<CustomerOrder> findByIdAndCustomerIdForUpdate(
        @Param("orderId") Long orderId,
        @Param("customerId") Long customerId
    );
}
