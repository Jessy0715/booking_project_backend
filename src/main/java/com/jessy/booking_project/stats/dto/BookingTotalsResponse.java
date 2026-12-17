package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "BookingTotalsResponse", description = "有效預約筆數（不含已拒絕、已取消）。total = pending + approved。")
public record BookingTotalsResponse(

        @Schema(description = "有效預約總筆數", example = "12",requiredMode = Schema.RequiredMode.REQUIRED)
        long total,

        @Schema(description = "審核中", example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
        long pending,

        @Schema(description = "已核准", example = "9", requiredMode = Schema.RequiredMode.REQUIRED)
        long approved
) {
}
