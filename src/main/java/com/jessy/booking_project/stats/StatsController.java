package com.jessy.booking_project.stats;

import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import com.jessy.booking_project.stats.dto.DashboardStatsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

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
                    需要 admin 權限。

                    只計使用日期落在 [`from`, `to`]（含頭尾）的 `pending` 與 `approved` 預約，已拒絕與已取消的不算。
                    `from`／`to` 沒給時，用本月（台北時間）的月初／月底；回應會帶回實際採用的期間。
                    `revenue` 以場地目前單價估算，不是實收金額。
                    """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "查詢成功", useReturnTypeSchema = true),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "起始日期晚於結束日期，或日期格式錯誤"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "沒帶 token 或已過期"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "不是 admin")
    })
    public ApiResponse<DashboardStatsResponse> getDashboardStats(
            @Parameter(description = "統計起始日（含），格式 yyyy-MM-dd；不給則為本月月初", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,

            @Parameter(description = "統計結束日（含），格式 yyyy-MM-dd；不給則為本月月底", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(statsService.getDashboard(from, to));
    }
}
