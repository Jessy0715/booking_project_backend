package com.jessy.booking_project.review.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 評價的對外形狀。契約 docs/api-contract.md §5.20。 */
@Schema(name = "ReviewResponse", description = "一則評價。沒寫評語時 `comment` 是空字串。")
public record ReviewResponse(

        @Schema(description = "評價 id", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,

        @Schema(description = "對應的預約 id", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        Long bookingId,

        @Schema(description = "場地 id", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        Long roomId,

        @Schema(description = "評價人名稱", example = "jessy", requiredMode = Schema.RequiredMode.REQUIRED)
        String userName,

        @Schema(description = "星等 1～5", example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
        Integer rating,

        @Schema(description = "評語", example = "光線很好，設備齊全。", requiredMode = Schema.RequiredMode.REQUIRED)
        String comment,

        @Schema(description = "評價時間，格式 `yyyy-MM-dd HH:mm:ss`", example = "2026-04-16 20:30:00",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String createdAt) {
}
