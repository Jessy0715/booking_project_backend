package com.jessy.booking_project.notification;

import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import com.jessy.booking_project.notification.dto.NotificationListResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications 站內通知")
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME)
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "我的通知（含未讀數）",
            description = "需要登入。最近 50 筆，新的在前，沒有分頁；unreadCount 是全部未讀數。")
    public ApiResponse<NotificationListResponse> listMine(@AuthenticationPrincipal AuthPrincipal me) {
        return ApiResponse.ok(notificationService.listMine(me));
    }

    @PatchMapping("/read-all")
    @Operation(summary = "全部標為已讀（冪等）", description = "需要登入。只影響自己的通知。")
    public ApiResponse<Void> markAllRead(@AuthenticationPrincipal AuthPrincipal me) {
        notificationService.markAllRead(me);
        return ApiResponse.okMessage("已全部標為已讀");
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "單筆標為已讀（冪等）",
            description = "需要登入。通知不存在或不是自己的一律回 404。")
    public ApiResponse<Void> markRead(
            @Parameter(description = "通知 id", example = "1", required = true) @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal me) {
        notificationService.markRead(id, me);
        return ApiResponse.okMessage("已標為已讀");
    }
}
