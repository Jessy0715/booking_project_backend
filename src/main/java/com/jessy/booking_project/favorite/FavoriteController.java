package com.jessy.booking_project.favorite;

import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import com.jessy.booking_project.room.dto.RoomResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
@Tag(name = "Favorites 收藏")
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME)
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    @Operation(summary = "我的收藏（回場地資料）",
            description = "需要登入。回場地完整資料（形狀同 GET /api/rooms 的每一筆），最近收藏的在前，沒有分頁。")
    public ApiResponse<List<RoomResponse>> listMine(@AuthenticationPrincipal AuthPrincipal me) {
        return ApiResponse.ok(favoriteService.listMine(me));
    }

    @PutMapping("/{roomId}")
    @Operation(summary = "加入收藏（冪等）",
            description = "需要登入。已收藏過再呼叫一次仍回成功。場地不存在回 404。")
    public ApiResponse<Void> add(
            @Parameter(description = "場地 id", example = "1", required = true) @PathVariable Long roomId,
            @AuthenticationPrincipal AuthPrincipal me) {
        favoriteService.add(roomId, me);
        return ApiResponse.okMessage("已加入收藏");
    }

    @DeleteMapping("/{roomId}")
    @Operation(summary = "取消收藏（冪等）",
            description = "需要登入。沒收藏過再呼叫也回成功。")
    public ApiResponse<Void> remove(
            @Parameter(description = "場地 id", example = "1", required = true) @PathVariable Long roomId,
            @AuthenticationPrincipal AuthPrincipal me) {
        favoriteService.remove(roomId, me);
        return ApiResponse.okMessage("已取消收藏");
    }
}
