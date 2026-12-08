package com.jessy.booking_project.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** AI 場地推薦的結果：1～3 個場地，依推薦程度排序。 */
@Schema(name = "RoomRecommendResponse", description = "AI 場地推薦的結果")
public record RoomRecommendResponse(

        @Schema(description = "推薦清單，1～3 筆，最適合的在前", requiredMode = Schema.RequiredMode.REQUIRED)
        List<Item> recommendations) {

    @Schema(name = "RoomRecommendation", description = "單一推薦")
    public record Item(

            @Schema(description = "場地 id，一定是資料庫裡存在的場地", example = "1",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            Long roomId,

            @Schema(description = "場地名稱", example = "Studio A — 日光大空間",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(description = "推薦理由（繁體中文）", example = "大面窗自然光充足，可容納 8 人，適合服裝外拍。",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            String reason) {
    }
}
