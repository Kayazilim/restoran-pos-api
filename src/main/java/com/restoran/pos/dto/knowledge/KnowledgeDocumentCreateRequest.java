package com.restoran.pos.dto.knowledge;

import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.entity.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Asistanın referans alacağı yeni restoran belgesi")
public record KnowledgeDocumentCreateRequest(
        @Schema(example = "K-20", description = "Boş bırakılırsa sıradaki K-nn kodu verilir")
        @Pattern(regexp = "[A-Z]{1,4}-[0-9]{1,4}", message = "Kod 'K-01' biçiminde olmalıdır")
        String code,

        @Schema(example = "Mevsimlik Menü")
        @NotBlank(message = "Başlık boş olamaz")
        @Size(max = 150, message = "Başlık en fazla 150 karakter olabilir")
        String title,

        @Schema(example = "MENU")
        @NotNull(message = "Belge türü zorunludur")
        DocumentType documentType,

        @Schema(example = "GENEL", description = "GENEL: herkes, PERSONEL: çalışanlar, YONETIM: yönetici")
        @NotNull(message = "Erişim düzeyi zorunludur")
        AccessLevel accessLevel,

        @Schema(example = "Balkabağı Çorbası: balkabağı, krema, tereyağı. Alerjenler: süt.")
        @NotBlank(message = "İçerik boş olamaz")
        @Size(max = 50000, message = "İçerik en fazla 50000 karakter olabilir")
        String content) {
}
