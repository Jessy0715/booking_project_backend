package com.jessy.booking_project.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "單筆站內通知")
public record NotificationResponse(
        @Schema(example = "1") Long id,
        @Schema(description = "booking_approved / booking_rejected", example = "booking_approved") String type,
        @Schema(example = "您預約的「A 棚」（2026-09-15）已核准") String message,
        @Schema(description = "相關預約 id，.ics 下載用 GET /api/bookings/{bookingId}/calendar.ics", example = "10") Long bookingId,
        @Schema(example = "false") boolean read,
        @Schema(example = "2026-09-09 10:22:00") String createdAt,
        @Schema(description = "只有 booking_approved 有值，其餘為 null") String googleCalendarUrl) {
}
