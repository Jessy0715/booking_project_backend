package com.jessy.booking_project.booking;

import com.jessy.booking_project.booking.dto.BookingCalendarFile;
import com.jessy.booking_project.config.ClockConfig;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Booking → 行事曆格式（iCalendar 檔、Google 日曆連結）。
 *
 * <p>兩種格式共用同一份標題、說明與起訖時間，放在一起才不會各改各的。
 * 時間一律換算成 UTC（結尾 Z），檔案裡就不必再附 VTIMEZONE 定義。
 */
@Component
public class BookingCalendarMapper {

    private static final DateTimeFormatter UTC_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private static final String GOOGLE_CALENDAR_BASE_URL =
            "https://calendar.google.com/calendar/render?action=TEMPLATE";

    private static final String CRLF = "\r\n";

    /** RFC 5545：一行最多 75 個位元組（不是字元），超過要折行。 */
    private static final int MAX_LINE_OCTETS = 75;

    public BookingCalendarFile toCalendarFile(Booking booking) {
        List<String> lines = List.of(
                "BEGIN:VCALENDAR",
                "VERSION:2.0",
                "PRODID:-//booking_project//Studio Booking//ZH-TW",
                "CALSCALE:GREGORIAN",
                "BEGIN:VEVENT",
                // UID 固定：同一筆預約重複匯入時，行事曆會更新而不是多一個事件
                "UID:booking-" + booking.getId() + "@booking-project",
                "DTSTAMP:" + UTC_STAMP.format(booking.getCreatedAt()),
                "DTSTART:" + stamp(booking, booking.getTimeSlot().startTime()),
                "DTEND:" + stamp(booking, booking.getTimeSlot().endTime()),
                "SUMMARY:" + escapeText(title(booking)),
                "DESCRIPTION:" + escapeText(description(booking)),
                "LOCATION:" + escapeText(booking.getRoom().getTitle()),
                "STATUS:" + (booking.getStatus() == BookingStatus.APPROVED ? "CONFIRMED" : "TENTATIVE"),
                "END:VEVENT",
                "END:VCALENDAR");

        String content = lines.stream()
                .map(this::fold)
                .collect(Collectors.joining(CRLF, "", CRLF));
        return new BookingCalendarFile("booking-" + booking.getId() + ".ics", content);
    }

    /**
     * 只有已核准的預約才能加入行事曆。
     * 加進使用者行事曆的事件是一份複本，之後被拒絕也收不回來，所以審核中不開放。
     */
    public static boolean canAddToCalendar(Booking booking) {
        return booking.getStatus() == BookingStatus.APPROVED;
    }

    /** 還不能加入行事曆的預約不給連結（回 null）。 */
    public String toGoogleCalendarUrl(Booking booking) {
        if (!canAddToCalendar(booking)) {
            return null;
        }
        String dates = stamp(booking, booking.getTimeSlot().startTime())
                + "/" + stamp(booking, booking.getTimeSlot().endTime());
        return GOOGLE_CALENDAR_BASE_URL
                + "&text=" + encode(title(booking))
                + "&dates=" + dates
                + "&details=" + encode(description(booking))
                + "&location=" + encode(booking.getRoom().getTitle());
    }

    /** 預約的日期與時段是台北當地時間。 */
    private String stamp(Booking booking, LocalTime time) {
        Instant instant = booking.getBookingDate()
                .atTime(time)
                .atZone(ClockConfig.BUSINESS_ZONE)
                .toInstant();
        return UTC_STAMP.format(instant);
    }

    private String title(Booking booking) {
        String suffix = booking.getStatus() == BookingStatus.PENDING ? "（審核中）" : "";
        return "攝影棚預約：" + booking.getRoom().getTitle() + suffix;
    }

    private String description(Booking booking) {
        String text = "預約編號：" + booking.getId()
                + "\n狀態：" + statusLabel(booking.getStatus());
        return booking.getReason().isBlank() ? text : text + "\n用途：" + booking.getReason();
    }

    private String statusLabel(BookingStatus status) {
        return switch (status) {
            case PENDING -> "審核中";
            case APPROVED -> "已核准";
            case REJECTED -> "已拒絕";
        };
    }

    /**
     * iCalendar 的文字跳脫。場地名稱與用途是使用者輸入，
     * 換行一定要轉掉，否則可以偽造出額外的欄位或事件。反斜線必須最先處理。
     */
    private String escapeText(String value) {
        return value.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\r", "\\n")
                .replace("\n", "\\n");
    }

    /** 逐一累加 code point 的 UTF-8 長度，避免把一個中文字從中間切開；續行以一個空白開頭。 */
    private String fold(String line) {
        StringBuilder folded = new StringBuilder();
        int octets = 0;
        for (int codePoint : line.codePoints().toArray()) {
            String character = Character.toString(codePoint);
            int size = character.getBytes(StandardCharsets.UTF_8).length;
            if (octets + size > MAX_LINE_OCTETS) {
                folded.append(CRLF).append(' ');
                octets = 1;
            }
            folded.append(character);
            octets += size;
        }
        return folded.toString();
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
