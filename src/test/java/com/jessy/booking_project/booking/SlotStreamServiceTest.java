package com.jessy.booking_project.booking;

import com.jessy.booking_project.room.RoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SlotStreamServiceTest {

    private static final Long ROOM_ID = 1L;
    private static final Long OTHER_ROOM_ID = 2L;
    private static final SlotChangedEvent EVENT =
            new SlotChangedEvent(ROOM_ID, "2026-09-15", "morning", "booked");

    @Mock
    private RoomService roomService;
    @Mock
    private SseEmitter emitter;
    @Mock
    private SseEmitter otherRoomEmitter;

    private SlotStreamService service;

    @BeforeEach
    void setUp() {
        service = new SlotStreamService(roomService);
    }

    @Test
    @DisplayName("subscribe：場地存在 → 回傳 emitter 並登記訂閱")
    void subscribe_whenRoomExists_registersEmitter() {
        service.subscribe(ROOM_ID);

        verify(roomService).requireRoom(ROOM_ID);
        assertThat(service.subscriberCount(ROOM_ID)).isEqualTo(1);
    }

    @Test
    @DisplayName("onSlotChanged：只推給訂閱同一場地的連線")
    void onSlotChanged_sendsOnlyToSameRoom() throws IOException {
        service.register(ROOM_ID, emitter);
        service.register(OTHER_ROOM_ID, otherRoomEmitter);

        service.onSlotChanged(EVENT);

        // 一次 connected + 一次 slot-changed
        verify(emitter, times(2)).send(any(SseEmitter.SseEventBuilder.class));
        verify(otherRoomEmitter, times(1)).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    @DisplayName("onSlotChanged：推送失敗 → 移除該連線，不影響其他連線")
    void onSlotChanged_whenSendFails_removesEmitter() throws IOException {
        SseEmitter healthy = org.mockito.Mockito.mock(SseEmitter.class);
        service.register(ROOM_ID, emitter);
        service.register(ROOM_ID, healthy);
        doThrow(new IOException("broken pipe")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));

        service.onSlotChanged(EVENT);

        assertThat(service.subscriberCount(ROOM_ID)).isEqualTo(1);
        verify(healthy, times(2)).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    @DisplayName("register：連線完成 callback 觸發 → 移除 emitter")
    void register_whenCompleted_removesEmitter() {
        org.mockito.ArgumentCaptor<Runnable> captor = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        service.register(ROOM_ID, emitter);
        verify(emitter).onCompletion(captor.capture());

        captor.getValue().run();

        assertThat(service.subscriberCount(ROOM_ID)).isZero();
    }

    @Test
    @DisplayName("register：逾時 callback 觸發 → 移除 emitter")
    void register_whenTimeout_removesEmitter() {
        org.mockito.ArgumentCaptor<Runnable> captor = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        service.register(ROOM_ID, emitter);
        verify(emitter).onTimeout(captor.capture());

        captor.getValue().run();

        assertThat(service.subscriberCount(ROOM_ID)).isZero();
    }

    @Test
    @DisplayName("heartbeat：對所有連線送心跳，失敗者被清掉")
    void heartbeat_removesDeadEmitters() throws IOException {
        service.register(ROOM_ID, emitter);
        doThrow(new IOException("closed")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));

        service.heartbeat();

        assertThat(service.subscriberCount(ROOM_ID)).isZero();
    }

    @Test
    @DisplayName("onSlotChanged：沒有訂閱者 → 不報錯")
    void onSlotChanged_whenNoSubscribers_doesNothing() throws IOException {
        service.onSlotChanged(EVENT);

        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
    }
}
