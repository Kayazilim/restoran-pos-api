package com.restoran.pos.validation;

import java.math.BigDecimal;

/** {@link ValidDiscount} ile doğrulanabilen istek. */
public interface Discountable {

    BigDecimal price();

    BigDecimal discountedPrice();
}
