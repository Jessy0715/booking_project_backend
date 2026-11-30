package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 後台儀表板統計。契約 §5.14。所有數字都只算使用日期落在 [from, to] 的有效預約。 */
@Schema(name = "DashboardStatsResponse", description = "後台儀表板統計。所有欄位一定有值。")
public record DashboardStatsResponse(

        @Schema(description = "統計起始日（含），格式 `yyyy-MM-dd`", example = "2026-11-01",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String from,

        @Schema(description = "統計結束日（含），格式 `yyyy-MM-dd`", example = "2026-11-30",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String to,

        @Schema(description = "期間內有效預約的筆數", requiredMode = Schema.RequiredMode.REQUIRED)
        BookingTotalsResponse bookings,

        @Schema(description = "期間內的預估營收", requiredMode = Schema.RequiredMode.REQUIRED)
        RevenueResponse revenue,

        @Schema(description = "各場地預約數，含 0 筆的場地。依筆數由多到少，同數依場地 id。",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<RoomStatResponse> rooms,

        @Schema(description = "各時段熱門度。固定三筆，順序 morning、afternoon、night。",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<TimeSlotStatResponse> timeSlots
) {
}
