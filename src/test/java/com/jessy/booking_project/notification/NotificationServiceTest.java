package com.jessy.booking_project.notification;

import com.jessy.booking_project.booking.Booking;
import com.jessy.booking_project.booking.BookingCalendarMapper;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.booking.TimeSlot;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.notification.dto.NotificationListResponse;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.security.AuthPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Long UID = 100L;

    @Mock
    private NotificationRepository repository;

    private NotificationService service;
    private Room room;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, new NotificationMapper(new BookingCalendarMapper()));
        room = new Room();
        room.setId(1L);
        room.setTitle("A 棚");
    }

    private Booking booking(BookingStatus status, Long userId, String rejectReason) {
        return Booking.builder().id(10L).room(room).userId(userId).userName("王小明")
                .bookingDate(LocalDate.of(2026, 9, 15)).timeSlot(TimeSlot.MORNING).reason("拍攝")
                .status(status).rejectReason(rejectReason).createdAt(Instant.parse("2026-09-09T10:22:00Z"))
                .build();
    }

    private AuthPrincipal me() {
        return new AuthPrincipal(UID, "user", "user");
    }

    private Notification saved() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("notify：核准 → 建 booking_approved 通知給預約人")
    void notify_whenApproved_createsApprovedNotification() {
        Booking b = booking(BookingStatus.APPROVED, UID, null);

        service.notifyBookingReviewed(b);

        Notification n = saved();
        assertThat(n.getType()).isEqualTo(NotificationType.BOOKING_APPROVED);
        assertThat(n.getUserId()).isEqualTo(UID);
        assertThat(n.getBooking()).isSameAs(b);
        assertThat(n.isRead()).isFalse();
        assertThat(n.getMessage()).contains("A 棚").contains("已核准");
    }

    @Test
    @DisplayName("notify：退回 → 建 booking_rejected 通知且訊息含原因")
    void notify_whenRejected_createsRejectedNotificationWithReason() {
        service.notifyBookingReviewed(booking(BookingStatus.REJECTED, UID, "場地維修"));

        Notification n = saved();
        assertThat(n.getType()).isEqualTo(NotificationType.BOOKING_REJECTED);
        assertThat(n.getMessage()).contains("場地維修");
    }

    @Test
    @DisplayName("notify：原因過長 → 訊息截到欄位上限")
    void notify_whenReasonTooLong_truncatesMessage() {
        service.notifyBookingReviewed(booking(BookingStatus.REJECTED, UID, "字".repeat(500)));

        assertThat(saved().getMessage()).hasSizeLessThanOrEqualTo(Notification.MESSAGE_MAX_LENGTH);
    }

    @Test
    @DisplayName("notify：預約沒有 userId（未登入預約）→ 不建通知")
    void notify_whenNoUser_doesNothing() {
        service.notifyBookingReviewed(booking(BookingStatus.APPROVED, null, null));

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("listMine：核准的通知帶 googleCalendarUrl 與 bookingId，退回的沒有；未讀數另外計算")
    void listMine_mapsApprovedWithCalendarUrl() {
        Notification approved = notification(1L, NotificationType.BOOKING_APPROVED, booking(BookingStatus.APPROVED, UID, null));
        Notification rejected = notification(2L, NotificationType.BOOKING_REJECTED, booking(BookingStatus.REJECTED, UID, "x"));
        when(repository.findLatestByUserId(eq(UID), any())).thenReturn(List.of(approved, rejected));
        when(repository.countByUserIdAndReadFalse(UID)).thenReturn(7L);

        NotificationListResponse result = service.listMine(me());

        assertThat(result.unreadCount()).isEqualTo(7L);
        assertThat(result.notifications()).hasSize(2);
        assertThat(result.notifications().get(0).bookingId()).isEqualTo(10L);
        assertThat(result.notifications().get(0).type()).isEqualTo("booking_approved");
        assertThat(result.notifications().get(0).googleCalendarUrl()).startsWith("https://");
        assertThat(result.notifications().get(1).googleCalendarUrl()).isNull();
        assertThat(result.notifications().get(0).createdAt()).isEqualTo("2026-09-09 10:22:00");
    }

    @Test
    @DisplayName("markRead：不存在或不是自己的（更新 0 筆）→ NOTIFICATION_NOT_FOUND")
    void markRead_whenNotOwnedOrMissing_throwsNotFound() {
        when(repository.markRead(5L, UID)).thenReturn(0);

        assertThatThrownBy(() -> service.markRead(5L, me()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }

    @Test
    @DisplayName("markRead：自己的通知 → 成功")
    void markRead_whenOwned_succeeds() {
        when(repository.markRead(5L, UID)).thenReturn(1);

        service.markRead(5L, me());

        verify(repository).markRead(5L, UID);
    }

    @Test
    @DisplayName("markAllRead：只用目前登入者的 uid 更新")
    void markAllRead_usesCurrentUserOnly() {
        service.markAllRead(me());

        verify(repository).markAllRead(UID);
    }

    private Notification notification(Long id, NotificationType type, Booking booking) {
        Notification n = new Notification();
        n.setId(id);
        n.setUserId(UID);
        n.setType(type);
        n.setBooking(booking);
        n.setMessage("m");
        n.setCreatedAt(Instant.parse("2026-09-09T10:22:00Z"));
        return n;
    }
}
