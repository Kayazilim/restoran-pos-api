package com.restoran.pos.dto.assistant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Vektör indeksi eşitleme sonucu (embedded, reused ve removed parça sayısıdır)")
public record IndexReport(int documents, int chunks, int embedded, int reused, int removed) {
}
