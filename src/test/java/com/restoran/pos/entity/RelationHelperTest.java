package com.restoran.pos.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Çift yönlü ilişki yardımcıları iki tarafı tutarlı tutar; koleksiyonlar dışarıdan değiştirilemez. */
class RelationHelperTest {

    @Test
    void helpersKeepBothSidesConsistent() {
        Bill bill = new Bill(null, Instant.now());
        CustomerOrder order = new CustomerOrder(null, null, "sub", "ad", OrderChannel.WAITER, null, null);
        Payment payment = new Payment(null, BigDecimal.ONE, PaymentMethod.CARD, "sub", "ad", "k", Instant.now());

        bill.addOrder(order);
        bill.addPayment(payment);
        assertThat(order.getBill()).isSameAs(bill);
        assertThat(payment.getBill()).isSameAs(bill);
        assertThat(bill.getOrders()).containsExactly(order);
        assertThat(bill.getPayments()).containsExactly(payment);
        assertThatThrownBy(() -> bill.getOrders().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> bill.getPayments().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> order.getItems().add(null)).isInstanceOf(UnsupportedOperationException.class);

        bill.removeOrder(order);
        bill.removePayment(payment);
        assertThat(order.getBill()).isNull();
        assertThat(payment.getBill()).isNull();
        assertThat(bill.getOrders()).isEmpty();
        assertThat(bill.getPayments()).isEmpty();
    }
}
