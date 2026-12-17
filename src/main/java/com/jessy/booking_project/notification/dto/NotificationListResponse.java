package com.jessy.booking_project.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "我的通知與未讀數")
public record NotificationListResponse(
        @Schema(description = "未讀總數（不受列表上限影響）", example = "2") long unreadCount,
        @Schema(description = "通知列表") List<NotificationResponse> notifications) {
}
