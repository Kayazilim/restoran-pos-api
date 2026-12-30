package com.restoran.pos.dto.assistant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Cevabın dayandığı belge parçası")
public record AssistantSource(
        @Schema(example = "K-02") String documentId,
        @Schema(example = "K-02-03") String chunkId,
        @Schema(example = "Alerjen Bilgileri") String title) {
}
