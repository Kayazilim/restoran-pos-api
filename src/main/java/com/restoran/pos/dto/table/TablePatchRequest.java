package com.restoran.pos.dto.table;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

@Schema(description = "PATCH ile kısmi güncelleme: yalnızca gönderilen alanlar değişir.")
public record TablePatchRequest(
        @Schema(description = "Birincil anahtar değiştirilemez; farklı bir id gönderilirse 400 döner.")
        @Positive(message = "id pozitif olmalıdır")
        Long id,

        @Min(value = 1, message = "Masa numarası en az 1 olmalıdır")
        @Max(value = 9999, message = "Masa numarası en fazla 9999 olabilir")
        Integer tableNumber,

        @Min(value = 1, message = "Kapasite en az 1 olmalıdır")
        @Max(value = 50, message = "Kapasite en fazla 50 olabilir")
        Integer capacity,

        @Pattern(regexp = "(?s).*\\S.*", message = "Konum yalnızca boşluk olamaz")
        @Size(max = 50, message = "Konum en fazla 50 karakter olabilir")
        String location,

        @Schema(description = "Masaya atanacak garson", example = "00000000-0000-4000-8000-000000000002")
        @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
                message = "waiterSub UUID biçiminde olmalıdır")
        String waiterSub,

        Boolean active) {
}
