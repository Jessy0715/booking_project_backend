package com.jessy.booking_project.booking;

import com.jessy.booking_project.booking.dto.BookingCreateRequest;
import com.jessy.booking_project.booking.dto.BookingResponse;
import com.jessy.booking_project.room.Room;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
@RequiredArgsConstructor
public class BookingMapper {

    private final BookingCalendarMapper calendarMapper;

    private static final DateTimeFormatter CREATED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    /** Request → 新 Entity。Room 由 Service 查好傳進來；userId 來自 token 不是 body。 */
    public Booking toEntity(BookingCreateRequest request, Room room, Long userId) {
        return Booking.builder()
                .room(room)
                .userId(userId)
                .userName(request.userName() == null ? "" : request.userName().trim())
                .bookingDate(request.date())
                .timeSlot(TimeSlot.fromValue(request.timeSlot()))
                .reason(request.reason() == null ? "" : request.reason().trim())
                .build();
    }

    /** 不需要評價狀態的情境（新建、審核），reviewed 一律為 false。 */
    public BookingResponse toResponse(Booking booking) {
        return toResponse(booking, false);
    }

    public BookingResponse toResponse(Booking booking, boolean reviewed) {
        return new BookingResponse(
                booking.getId(),
                booking.getRoom().getId(),        // ← 走關聯。LAZY 時這裡才發 SQL 查 Room
                booking.getRoom().getTitle(),
                booking.getUserId(),
                booking.getUserName(),
                booking.getBookingDate().toString(),   // LocalDate.toString() = yyyy-MM-dd
                booking.getTimeSlot().value(),         // MORNING → "morning"
                booking.getReason(),
                booking.getStatus().value(),           // PENDING → "pending"
                CREATED_AT_FORMAT.format(booking.getCreatedAt()),
                booking.getRejectReason(),
                calendarMapper.toGoogleCalendarUrl(booking),
                booking.getCouponCode(),
                booking.getOriginalPrice(),
                booking.getDiscountAmount(),
                finalPrice(booking),
                reviewed);
    }

    /** 沒用優惠碼（價格欄位為 null）時不回應付金額。 */
    private Integer finalPrice(Booking booking) {
        if (booking.getOriginalPrice() == null || booking.getDiscountAmount() == null) {
            return null;
        }
        return booking.getOriginalPrice() - booking.getDiscountAmount();
    }
}
