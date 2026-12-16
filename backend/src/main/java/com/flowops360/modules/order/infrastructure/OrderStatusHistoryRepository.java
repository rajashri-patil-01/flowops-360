package com.flowops360.modules.order.infrastructure;

import com.flowops360.modules.order.domain.OrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {

    List<OrderStatusHistory> findByOrganizationIdAndOrderIdOrderByCreatedAtAscIdAsc(
            Long organizationId, Long orderId);
}
