package com.jessy.booking_project.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 即時時段狀態（SSE）。公開端點：路徑落在 SecurityConfig 的 GET /api/rooms/** permitAll 之下。 */
@RestController
@RequestMapping("/api/rooms/{roomId}/slots/stream")
@RequiredArgsConstructor
@Tag(name = "Rooms 場地")
public class SlotStreamController {

    private final SlotStreamService slotStreamService;

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(
            summary = "訂閱某場地的時段變動（SSE）",
            description = """
                    不用登入。回應為 text/event-stream，不包 success/data。
                    事件 `slot-changed`，data 為 JSON：`{"roomId":1,"date":"2026-09-15","timeSlot":"morning","status":"booked"}`，
                    status 為 `booked`（被佔用）或 `released`（釋出）。連線建立時會先收到 `connected` 事件，之後每 25 秒有心跳註解。
                    場地不存在回 404 JSON。
                    """)
    public SseEmitter stream(@PathVariable Long roomId) {
        return slotStreamService.subscribe(roomId);
    }
}
