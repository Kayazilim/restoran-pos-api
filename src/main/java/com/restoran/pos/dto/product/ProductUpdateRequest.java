package com.restoran.pos.dto.product;

import com.restoran.pos.validation.ValidDiscount;
import com.restoran.pos.validation.Discountable;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "PUT ile tam güncelleme: tüm alanlar gönderilir; gönderilmeyen isteğe bağlı alanlar (açıklama) boşaltılır.")
@ValidDiscount
public record ProductUpdateRequest(
        @Schema(description = "Ürün adı (benzersiz)", example = "Fıstıklı Kadayıf")
        @NotBlank(message = "Ürün adı boş olamaz")
        @Size(max = 100, message = "Ürün adı en fazla 100 karakter olabilir")
        String name,

        @Schema(description = "Ürün açıklaması", example = "Bol Antep fıstıklı kadayıf")
        @Pattern(regexp = "(?s).*\\S.*", message = "Açıklama yalnızca boşluk olamaz")
        @Size(max = 500, message = "Açıklama en fazla 500 karakter olabilir")
        String description,

        @Schema(description = "Menü kategorisi", example = "Tatlılar")
        @NotBlank(message = "Kategori boş olamaz")
        @Size(max = 50, message = "Kategori en fazla 50 karakter olabilir")
        String category,

        @Schema(description = "Birim fiyat (TL)", example = "260.00")
        @NotNull(message = "Fiyat zorunludur")
        @DecimalMin(value = "0.01", message = "Fiyat 0'dan büyük olmalıdır")
        @Digits(integer = 8, fraction = 2, message = "Fiyat en fazla 8 tam ve 2 ondalık basamak içerebilir")
        BigDecimal price,

        @Schema(description = "İndirimli birim fiyat (TL); fiyattan küçük olmalıdır", example = "200.00")
        @Digits(integer = 8, fraction = 2, message = "İndirimli fiyat en fazla 8 tam ve 2 ondalık basamak içerebilir")
        BigDecimal discountedPrice,

        @Schema(description = "Stok adedi", example = "20")
        @NotNull(message = "Stok adedi zorunludur")
        @PositiveOrZero(message = "Stok adedi negatif olamaz")
        @Max(value = 100000, message = "Stok adedi en fazla 100000 olabilir")
        Integer stockQuantity,

        @ArraySchema(arraySchema = @Schema(description = "Alerjenler (boş liste: alerjen yok)"),
                schema = @Schema(example = "gluten"))
        @NotNull(message = "Alerjen listesi zorunludur (alerjen yoksa boş liste gönderin)")
        @Size(max = 10, message = "En fazla 10 alerjen girilebilir")
        List<@NotBlank(message = "Alerjen adı boş olamaz")
             @Size(max = 40, message = "Alerjen adı en fazla 40 karakter olabilir") String> allergens,

        @Schema(description = "Menüde gösterilsin mi?", example = "true")
        @NotNull(message = "active alanı zorunludur")
        Boolean active) implements Discountable {
}
