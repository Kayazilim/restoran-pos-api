package com.restoran.pos.dto.table;

import com.restoran.pos.entity.RestaurantTable;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Masa")
public record TableResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "1") Integer tableNumber,
        @Schema(example = "4") Integer capacity,
        @Schema(example = "Salon") String location,
        boolean active,
        @Schema(description = "Masada açık adisyon varsa true") boolean occupied,
        @Schema(description = "Garsonun kimlik servisindeki kimliği", example = "00000000-0000-4000-8000-000000000002")
        String waiterSub,
        @Schema(example = "Ahmet Garson") String waiterName,
        Instant createdAt,
        Instant updatedAt) {

    public static TableResponse from(RestaurantTable table, boolean occupied) {
        return new TableResponse(table.getId(), table.getTableNumber(), table.getCapacity(), table.getLocation(),
                table.isActive(), occupied,
                table.getWaiterSub(), table.getWaiterName(),
                table.getCreatedAt(), table.getUpdatedAt());
    }
}
