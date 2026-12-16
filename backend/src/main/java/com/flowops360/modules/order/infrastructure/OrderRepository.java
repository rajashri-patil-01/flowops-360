package com.flowops360.modules.order.infrastructure;

import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<Order> findWithItemsByIdAndOrganizationId(Long id, Long organizationId);

    @Query("""
            SELECT o FROM Order o
            WHERE o.organizationId = :orgId
              AND (:status IS NULL OR o.status = :status)
              AND (:customerId IS NULL OR o.customerId = :customerId)
              AND (:search IS NULL OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    Page<Order> searchOrders(@Param("orgId") Long organizationId,
                             @Param("status") OrderStatus status,
                             @Param("customerId") Long customerId,
                             @Param("search") String search,
                             Pageable pageable);
}
