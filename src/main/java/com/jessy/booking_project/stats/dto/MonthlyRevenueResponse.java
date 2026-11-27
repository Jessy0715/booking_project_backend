package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "MonthlyRevenueResponse",
        description = "本月預估營收（元）。以場地目前的時段單價計算。estimated = approved + pending。")
public record MonthlyRevenueResponse(

        @Schema(description = "統計月份，格式 `yyyy-MM`", example = "2026-11",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String month,

        @Schema(description = "本月有效預約筆數", example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
        long bookingCount,

        @Schema(description = "預估營收合計", example = "15000", requiredMode = Schema.RequiredMode.REQUIRED)
        long estimated,

        @Schema(description = "其中已核准的金額", example = "12000", requiredMode = Schema.RequiredMode.REQUIRED)
        long approved,

        @Schema(description = "其中審核中的金額", example = "3000", requiredMode = Schema.RequiredMode.REQUIRED)
        long pending
) {
}
