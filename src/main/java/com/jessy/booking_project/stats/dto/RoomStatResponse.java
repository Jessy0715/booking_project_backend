package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "RoomStatResponse", description = "單一場地在查詢期間的有效預約數")
public record RoomStatResponse(

        @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        Long roomId,

        @Schema(example = "Studio A — 日光大空間", requiredMode = Schema.RequiredMode.REQUIRED)
        String roomTitle,

        @Schema(example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
        long bookingCount
) {
}
