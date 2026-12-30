package com.restoran.pos.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** İndirimli fiyat verildiyse 0'dan büyük ve fiyattan küçük olmalıdır; hata discountedPrice alanına bağlanır. */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DiscountValidator.class)
public @interface ValidDiscount {

    String MESSAGE = "İndirimli fiyat 0'dan büyük ve fiyattan küçük olmalıdır";

    String message() default MESSAGE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
