package com.jessy.booking_project.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "單筆站內通知")
public record NotificationResponse(
        @Schema(description = "通知 id", example = "1") Long id,
        @Schema(description = "通知類型：booking_approved / booking_rejected", example = "booking_approved") String type,
        @Schema(description = "通知內容，可直接顯示給使用者", example = "您預約的「A 棚」（2026-09-15）已核准") String message,
        @Schema(description = "相關預約 id，.ics 下載用 GET /api/bookings/{bookingId}/calendar.ics", example = "10") Long bookingId,
        @Schema(description = "是否已讀", example = "false") boolean read,
        @Schema(description = "建立時間，格式 `yyyy-MM-dd HH:mm:ss`", example = "2026-09-09 10:22:00") String createdAt,
        @Schema(description = "只有 booking_approved 有值，其餘為 null") String googleCalendarUrl) {
}
