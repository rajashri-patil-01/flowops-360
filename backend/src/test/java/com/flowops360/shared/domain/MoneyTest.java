package com.flowops360.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void addsAndSubtractsMatchingCurrencyWithScaleTwo() {
        Money a = new Money(new BigDecimal("10.125"), "usd");
        Money b = new Money(new BigDecimal("5.00"), "USD");

        assertThat(a.amount()).isEqualByComparingTo("10.13");
        assertThat(a.currency()).isEqualTo("USD");
        assertThat(a.add(b).amount()).isEqualByComparingTo("15.13");
        assertThat(a.subtract(b).amount()).isEqualByComparingTo("5.13");
    }

    @Test
    void rejectsCurrencyMismatch() {
        Money usd = new Money(BigDecimal.TEN, "USD");
        Money eur = new Money(BigDecimal.TEN, "EUR");

        assertThatThrownBy(() -> usd.add(eur))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Currency mismatch");
    }
}
