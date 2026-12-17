package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "TimeSlotStatResponse", description = "單一時段在查詢期間的有效預約數")
public record TimeSlotStatResponse(

        @Schema(description = "時段", example = "morning", allowableValues = {"morning", "afternoon", "night"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String timeSlot,

        @Schema(description = "期間內此時段的有效預約筆數", example = "4",requiredMode = Schema.RequiredMode.REQUIRED)
        long bookingCount
) {
}
