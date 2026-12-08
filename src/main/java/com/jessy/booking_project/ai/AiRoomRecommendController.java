package com.jessy.booking_project.ai;

import com.jessy.booking_project.ai.dto.RoomRecommendRequest;
import com.jessy.booking_project.ai.dto.RoomRecommendResponse;
import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI 場地推薦。需登入（SecurityConfig），一般會員可用；每次呼叫都會花錢。 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@Tag(name = "AI 輔助")
public class AiRoomRecommendController {

    private final AiRoomRecommendService aiRoomRecommendService;

    @PostMapping("/room-recommendations")
    @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME)
    @Operation(
            summary = "依拍攝需求推薦場地（需登入）",
            description = """
                    輸入拍攝需求，AI 從現有場地挑 1～3 個並附理由。通常需 2～10 秒，前端請顯示 loading。
                    AI 失敗回 503 與友善訊息，不影響其他功能。
                    """)
    public ApiResponse<RoomRecommendResponse> recommend(@Valid @RequestBody RoomRecommendRequest request) {
        return ApiResponse.ok(aiRoomRecommendService.recommend(request));
    }
}
