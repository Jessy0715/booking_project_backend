package com.jessy.booking_project.stats;

import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import com.jessy.booking_project.stats.dto.DashboardStatsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** SecurityConfig 已限 /api/admin/** 為 ADMIN。 */
@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
@Tag(name = "Stats 統計")
public class StatsController {

    private final StatsService statsService;

    @GetMapping
    @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME)
    @Operation(
            summary = "後台儀表板統計（admin）",
            description = """
                    需要 admin 權限。沒有參數。

                    只計 `pending` 與 `approved`，已拒絕與已取消的不算。
                    `bookings`、`rooms`、`timeSlots` 是全期間（含未來日期）；
                    `monthlyRevenue` 只算使用日期在本月（台北時間）的預約，以場地目前單價估算。
                    """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "查詢成功", useReturnTypeSchema = true),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "沒帶 token 或已過期"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "不是 admin")
    })
    public ApiResponse<DashboardStatsResponse> getDashboardStats() {
        return ApiResponse.ok(statsService.getDashboard());
    }
}
