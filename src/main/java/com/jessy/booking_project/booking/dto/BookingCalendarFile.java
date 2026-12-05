package com.jessy.booking_project.booking.dto;

/** 下載用的行事曆檔。不是 JSON 回應：Controller 會把 content 原樣當檔案內容送出。 */
public record BookingCalendarFile(String fileName, String content) {
}
