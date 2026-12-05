package com.jessy.booking_project.booking;

import com.jessy.booking_project.room.Room;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class BookingCalendarMapperTest {

    private final BookingCalendarMapper mapper = new BookingCalendarMapper();

    private Booking booking(TimeSlot slot, BookingStatus status, String reason) {
        Room room = new Room();
        room.setId(1L);
        room.setTitle("A 棚");
        return Booking.builder()
                .id(10L)
                .room(room)
                .userName("王小明")
                .bookingDate(LocalDate.of(2026, 9, 15))
                .timeSlot(slot)
                .reason(reason)
                .status(status)
                .createdAt(Instant.parse("2026-09-01T00:00:00Z"))
                .build();
    }

    private String ics(Booking booking) {
        return mapper.toCalendarFile(booking).content();
    }

    @ParameterizedTest
    @CsvSource({
            "MORNING,   20260915T010000Z, 20260915T040000Z",
            "AFTERNOON, 20260915T050000Z, 20260915T090000Z",
            "NIGHT,     20260915T100000Z, 20260915T140000Z"
    })
    @DisplayName("各時段的台北時間換算成 UTC")
    void toCalendarFile_convertsSlotTimesToUtc(TimeSlot slot, String start, String end) {
        assertThat(ics(booking(slot, BookingStatus.APPROVED, "")))
                .contains("DTSTART:" + start + "\r\n", "DTEND:" + end + "\r\n");
    }

    @ParameterizedTest
    @CsvSource({"APPROVED, CONFIRMED", "PENDING, TENTATIVE"})
    @DisplayName("審核狀態對應到事件狀態")
    void toCalendarFile_mapsStatus(BookingStatus status, String expected) {
        assertThat(ics(booking(TimeSlot.MORNING, status, "")))
                .contains("STATUS:" + expected + "\r\n");
    }

    @Test
    @DisplayName("用途裡的換行、逗號、分號、反斜線要跳脫，不能偽造出新欄位")
    void toCalendarFile_escapesUserText() {
        String content = ics(booking(TimeSlot.MORNING, BookingStatus.APPROVED, "a,b;c\\d\r\nEND:VEVENT"));

        assertThat(content.replace("\r\n ", ""))
                .contains("用途：a\\,b\\;c\\\\d\\nEND:VEVENT\r\n");
    }

    @Test
    @DisplayName("長的中文內容折行後每行不超過 75 位元組，接回去內容不變")
    void toCalendarFile_foldsLongLines() {
        String reason = "商品拍攝".repeat(40);

        String content = ics(booking(TimeSlot.MORNING, BookingStatus.APPROVED, reason));

        assertThat(content.split("\r\n"))
                .allSatisfy(line -> assertThat(line.getBytes(StandardCharsets.UTF_8).length)
                        .isLessThanOrEqualTo(75));
        assertThat(content.replace("\r\n ", "")).contains(reason);
    }

    @Test
    @DisplayName("Google 日曆連結帶時間與編碼後的標題")
    void toGoogleCalendarUrl_buildsTemplateLink() {
        String url = mapper.toGoogleCalendarUrl(booking(TimeSlot.MORNING, BookingStatus.APPROVED, "a&b"));

        assertThat(url)
                .startsWith("https://calendar.google.com/calendar/render?action=TEMPLATE&text=")
                .contains("&dates=20260915T010000Z/20260915T040000Z&", "a%26b")
                .doesNotContain(" ");
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "REJECTED"})
    @DisplayName("審核中或已拒絕的預約沒有 Google 日曆連結")
    void toGoogleCalendarUrl_whenNotApproved_returnsNull(BookingStatus status) {
        assertThat(mapper.toGoogleCalendarUrl(booking(TimeSlot.MORNING, status, "")))
                .isNull();
    }
}
