package com.jessy.booking_project.review.dto;

import com.jessy.booking_project.review.Review;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 送出評價的輸入。預約由路徑決定、身分取自 token，所以 body 只有星等與評語。 */
@Schema(name = "ReviewCreateRequest", description = "送出評價的輸入")
public record ReviewCreateRequest(

        @NotNull(message = "請選擇評分")
        @Min(value = 1, message = "評分必須介於 1 到 5")
        @Max(value = 5, message = "評分必須介於 1 到 5")
        @Schema(description = "星等 1～5", example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
        Integer rating,

        @Size(max = Review.CONTENT_MAX_LENGTH, message = "評語請在 500 字以內")
        @Schema(description = "評語，選填，最多 500 字", example = "光線很好，設備齊全。")
        String comment) {
}
