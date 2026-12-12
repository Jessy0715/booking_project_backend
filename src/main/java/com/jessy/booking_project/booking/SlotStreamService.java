package com.jessy.booking_project.booking;

import com.jessy.booking_project.room.RoomService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 管理各場地的 SSE 訂閱，並在時段變動 commit 後推播。
 *
 * <p>emitter 存在記憶體：只適用單一實例部署；多實例要改走 Redis pub/sub 之類的廣播。
 * 連線完成／逾時／錯誤、或推送失敗時都會移除 emitter，避免洩漏。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlotStreamService {

    public static final String EVENT_SLOT_CHANGED = "slot-changed";
    private static final String EVENT_CONNECTED = "connected";
    /** 反向代理常在約 60 秒無資料時斷線，所以心跳要比這短。 */
    private static final long HEARTBEAT_SECONDS = 25;
    /** 逾時後瀏覽器的 EventSource 會自動重連，不必設太長。 */
    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private final RoomService roomService;

    private final Map<Long, Set<SseEmitter>> emittersByRoom = new ConcurrentHashMap<>();
    private ScheduledExecutorService heartbeatExecutor;

    @PostConstruct
    void startHeartbeat() {
        heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "slot-stream-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeatExecutor.scheduleAtFixedRate(this::heartbeat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stopHeartbeat() {
        heartbeatExecutor.shutdownNow();
    }

    /** 訂閱某場地；場地不存在在串流開始前就回 404。 */
    public SseEmitter subscribe(Long roomId) {
        roomService.requireRoom(roomId);
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        register(roomId, emitter);
        return emitter;
    }

    void register(Long roomId, SseEmitter emitter) {
        emittersByRoom.computeIfAbsent(roomId, id -> new CopyOnWriteArraySet<>()).add(emitter);
        emitter.onCompletion(() -> remove(roomId, emitter));
        emitter.onTimeout(() -> remove(roomId, emitter));
        emitter.onError(e -> remove(roomId, emitter));
        // 先送一則事件，讓瀏覽器立刻收到 200 與 headers，onopen 才會觸發
        send(roomId, emitter, SseEmitter.event().name(EVENT_CONNECTED).data("ok"));
    }

    /** 預設 AFTER_COMMIT：交易回滾（例如撞到唯一索引）就不會推播。 */
    @TransactionalEventListener
    public void onSlotChanged(SlotChangedEvent event) {
        for (SseEmitter emitter : emittersOf(event.roomId())) {
            send(event.roomId(), emitter, SseEmitter.event().name(EVENT_SLOT_CHANGED).data(event));
        }
    }

    void heartbeat() {
        emittersByRoom.forEach((roomId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                send(roomId, emitter, SseEmitter.event().comment("heartbeat"));
            }
        });
    }

    int subscriberCount(Long roomId) {
        return emittersOf(roomId).size();
    }

    private Set<SseEmitter> emittersOf(Long roomId) {
        return emittersByRoom.getOrDefault(roomId, Set.of());
    }

    private void send(Long roomId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            // 連線已斷：移除即可，不是系統錯誤
            log.debug("SSE 推送失敗，移除連線：roomId={}", roomId);
            remove(roomId, emitter);
        }
    }

    private void remove(Long roomId, SseEmitter emitter) {
        emittersByRoom.computeIfPresent(roomId, (id, emitters) -> {
            emitters.remove(emitter);
            return emitters.isEmpty() ? null : emitters;
        });
    }
}
