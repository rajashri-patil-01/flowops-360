package com.flowops360.modules.inventory.domain;

import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.InsufficientStockException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryUnitTest {

    @Test
    void enforcesAvailableEqualsTotalMinusReservedAndPreventsOverselling() {
        Inventory inv = new Inventory(1L, 10L, 20L, 10, 3);
        assertThat(inv.getAvailableQuantity()).isEqualTo(10);

        inv.reserve(6);
        assertThat(inv.getOnHandQuantity()).isEqualTo(10);
        assertThat(inv.getReservedQuantity()).isEqualTo(6);
        assertThat(inv.getAvailableQuantity()).isEqualTo(4);

        assertThatThrownBy(() -> inv.reserve(5))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(inv.getReservedQuantity()).isEqualTo(6);
    }

    @Test
    void preventsReducingStockBelowReservedAndTracksDamagedSeparately() {
        Inventory inv = new Inventory(1L, 10L, 20L, 10, 2);
        inv.reserve(4);

        assertThatThrownBy(() -> inv.adjustSellable(-7))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("below reserved");

        inv.moveSellableToDamaged(3);
        assertThat(inv.getOnHandQuantity()).isEqualTo(7);
        assertThat(inv.getDamagedQuantity()).isEqualTo(3);
        assertThat(inv.getAvailableQuantity()).isEqualTo(3);
        assertThat(inv.getTotalPhysicalQuantity()).isEqualTo(10);
    }

    @Test
    void releasesAndDeductsReservedStockProperly() {
        Inventory inv = new Inventory(1L, 10L, 20L, 12, 2);
        inv.reserve(5);
        inv.release(2);
        assertThat(inv.getReservedQuantity()).isEqualTo(3);
        assertThat(inv.getAvailableQuantity()).isEqualTo(9);

        inv.deductReserved(3);
        assertThat(inv.getOnHandQuantity()).isEqualTo(9);
        assertThat(inv.getReservedQuantity()).isEqualTo(0);
        assertThat(inv.getAvailableQuantity()).isEqualTo(9);
    }

    @Test
    void enforcesOrderStateMachineTransitions() {
        assertThat(OrderStatus.DRAFT.canTransitionTo(OrderStatus.CONFIRMED)).isTrue();
        assertThat(OrderStatus.DRAFT.canTransitionTo(OrderStatus.DELIVERED)).isFalse();
        assertThat(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PROCESSING)).isTrue();
        assertThat(OrderStatus.PROCESSING.canTransitionTo(OrderStatus.PARTIALLY_SHIPPED)).isTrue();
        assertThat(OrderStatus.PARTIALLY_SHIPPED.canTransitionTo(OrderStatus.SHIPPED)).isTrue();
        assertThat(OrderStatus.SHIPPED.canTransitionTo(OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStatus.SHIPPED.canTransitionTo(OrderStatus.DELIVERED)).isTrue();
        assertThat(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.RETURNED)).isTrue();
    }
}
