package com.restoran.pos.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.math.BigDecimal;

public class DiscountValidator implements ConstraintValidator<ValidDiscount, Discountable> {

    /** PATCH sonrası birleşik kayıt da aynı kuralla denetlenir. */
    public static boolean isValidDiscount(BigDecimal price, BigDecimal discountedPrice) {
        if (discountedPrice == null) {
            return true;
        }
        return discountedPrice.signum() > 0 && (price == null || discountedPrice.compareTo(price) < 0);
    }

    @Override
    public boolean isValid(Discountable value, ConstraintValidatorContext context) {
        if (value == null || isValidDiscount(value.price(), value.discountedPrice())) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("discountedPrice")
                .addConstraintViolation();
        return false;
    }
}
