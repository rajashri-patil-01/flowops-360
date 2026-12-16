package com.flowops360.modules.inventory.infrastructure;

import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.StockReservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {

    List<StockReservation> findByOrganizationIdAndOrderIdAndStatusOrderByWarehouseIdAscProductIdAsc(
            Long organizationId, Long orderId, ReservationStatus status);

    List<StockReservation> findByOrganizationIdAndOrderIdOrderByWarehouseIdAscProductIdAsc(
            Long organizationId, Long orderId);

    List<StockReservation> findByStatusAndExpiresAtBefore(ReservationStatus status, Instant cutoff);
}
