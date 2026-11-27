package com.jessy.booking_project.stats.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 後台儀表板統計。契約 §5.14。 */
@Schema(name = "DashboardStatsResponse", description = "後台儀表板統計。所有欄位一定有值。")
public record DashboardStatsResponse(

        @Schema(description = "全期間有效預約的筆數", requiredMode = Schema.RequiredMode.REQUIRED)
        BookingTotalsResponse bookings,

        @Schema(description = "本月（依使用日期、台北時間）的預估營收",
                requiredMode = Schema.RequiredMode.REQUIRED)
        MonthlyRevenueResponse monthlyRevenue,

        @Schema(description = "各場地預約數，含 0 筆的場地。依筆數由多到少，同數依場地 id。",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<RoomStatResponse> rooms,

        @Schema(description = "各時段熱門度。固定三筆，順序 morning、afternoon、night。",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<TimeSlotStatResponse> timeSlots
) {
}
