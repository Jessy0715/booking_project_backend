package com.jessy.booking_project.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** AI 場地推薦的輸入：使用者用自然語言描述拍攝需求。 */
@Schema(name = "RoomRecommendRequest", description = "AI 場地推薦的輸入")
public record RoomRecommendRequest(

        @NotBlank(message = "請輸入拍攝需求")
        @Size(max = 200, message = "拍攝需求請在 200 字以內")
        @Schema(description = "拍攝需求，1～200 字", example = "6 人服裝外拍、要自然光",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String requirement) {
}
