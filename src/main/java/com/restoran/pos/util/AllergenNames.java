package com.restoran.pos.util;

import com.restoran.pos.entity.Allergen;

import java.text.Collator;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Alerjen adlarının normalizasyonu ve yanıtlardaki (ad listesi) görünümü.
 */
public final class AllergenNames {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private AllergenNames() {
    }

    public static String normalize(String name) {
        return name.trim().toLowerCase(TURKISH);
    }

    /** İlişki sırasız (Set) olduğundan adlar Türkçe alfabetik sırayla döner. */
    public static List<String> of(Collection<Allergen> allergens) {
        return allergens.stream().map(Allergen::getName).sorted(Collator.getInstance(TURKISH)::compare).toList();
    }
}
