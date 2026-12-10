package com.jessy.booking_project.notification;

import com.jessy.booking_project.booking.Booking;
import com.jessy.booking_project.booking.BookingCalendarMapper;
import com.jessy.booking_project.notification.dto.NotificationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
@RequiredArgsConstructor
public class NotificationMapper {

    private static final DateTimeFormatter CREATED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private final BookingCalendarMapper calendarMapper;

    /** 要在交易內呼叫：會讀 booking 與 room（已由查詢 fetch join）。 */
    public NotificationResponse toResponse(Notification n) {
        Booking booking = n.getBooking();
        String googleUrl = n.getType() == NotificationType.BOOKING_APPROVED
                ? calendarMapper.toGoogleCalendarUrl(booking)
                : null;
        return new NotificationResponse(
                n.getId(),
                n.getType().value(),
                n.getMessage(),
                booking.getId(),
                n.isRead(),
                CREATED_AT_FORMAT.format(n.getCreatedAt()),
                googleUrl);
    }
}
