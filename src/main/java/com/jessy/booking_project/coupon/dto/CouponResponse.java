package com.jessy.booking_project.coupon.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 優惠碼的對外形狀。契約 §5.25。 */
@Schema(name = "CouponResponse", description = "一組優惠碼（後台用）。")
public record CouponResponse(

        @Schema(description = "優惠碼 id", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,

        @Schema(description = "優惠碼（大寫）", example = "SPRING20", requiredMode = Schema.RequiredMode.REQUIRED)
        String code,

        @Schema(description = "折扣方式", example = "percent", allowableValues = {"percent", "fixed"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String type,

        @Schema(description = "折扣數值：percent 為百分比，fixed 為金額", example = "20",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int value,

        @Schema(description = "使用次數上限", example = "100", requiredMode = Schema.RequiredMode.REQUIRED)
        int maxUses,

        @Schema(description = "已使用次數", example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
        int usedCount,

        @Schema(description = "到期時間，格式 `yyyy-MM-dd HH:mm:ss`（UTC）", example = "2026-12-31 15:59:59",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String expiresAt,

        @Schema(description = "建立時間，格式 `yyyy-MM-dd HH:mm:ss`（UTC）", example = "2026-12-01 10:00:00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String createdAt
) {
}
