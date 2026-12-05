package com.jessy.booking_project.booking;

import java.time.LocalTime;

/**
 * 一天固定三個時段。DB 存 name（MORNING），API 用 value（morning）。
 *
 * <p>起訖時間是行事曆功能用的營業地（台北）時間，要和前端預約頁顯示的時段一致。
 */
public enum TimeSlot {
    MORNING("morning", LocalTime.of(9, 0), LocalTime.of(12, 0)),
    AFTERNOON("afternoon", LocalTime.of(13, 0), LocalTime.of(17, 0)),
    NIGHT("night", LocalTime.of(18, 0), LocalTime.of(22, 0));

    private final String value;
    private final LocalTime startTime;
    private final LocalTime endTime;

    TimeSlot(String value, LocalTime startTime, LocalTime endTime) {
        this.value = value;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public String value() {
        return value;
    }

    public LocalTime startTime() {
        return startTime;
    }

    public LocalTime endTime() {
        return endTime;
    }

    public static TimeSlot fromValue(String value) {
        for (TimeSlot slot : values()) {
            if (slot.value.equalsIgnoreCase(value)) {
                return slot;
            }
        }
        throw new IllegalArgumentException("timeSlot 必須是 morning / afternoon / night");
    }
}
