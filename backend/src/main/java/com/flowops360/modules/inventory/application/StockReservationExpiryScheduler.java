package com.flowops360.modules.inventory.application;

import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.StockReservation;
import com.flowops360.modules.inventory.infrastructure.StockReservationRepository;
import com.flowops360.shared.application.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Releases unpaid expired stock reservations automatically so inventory never remains stuck.
 */
@Component
public class StockReservationExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(StockReservationExpiryScheduler.class);

    private final StockReservationRepository reservationRepository;
    private final InventoryService inventoryService;

    public StockReservationExpiryScheduler(
            StockReservationRepository reservationRepository,
            InventoryService inventoryService
    ) {
        this.reservationRepository = reservationRepository;
        this.inventoryService = inventoryService;
    }

    @Scheduled(fixedDelayString = "${flowops.inventory.expiry-sweep-ms:60000}")
    public void releaseExpiredReservations() {
        List<StockReservation> expired = reservationRepository
                .findByStatusAndExpiresAtBefore(ReservationStatus.ACTIVE, Instant.now());
        if (expired.isEmpty()) {
            return;
        }

        Map<Long, List<StockReservation>> byOrderId = expired.stream()
                .collect(Collectors.groupingBy(StockReservation::getOrderId));

        for (Map.Entry<Long, List<StockReservation>> entry : byOrderId.entrySet()) {
            Long orgId = entry.getValue().get(0).getOrganizationId();
            Long orderId = entry.getKey();
            TenantContext.setContext(orgId, null, false);
            try {
                inventoryService.releaseReservationsForOrder(
                        orgId, orderId, ReservationStatus.EXPIRED, "Reservation TTL expired");
            } catch (Exception ex) {
                log.error("Failed to release expired reservation for order {}", orderId, ex);
            } finally {
                TenantContext.clear();
            }
        }
    }
}
