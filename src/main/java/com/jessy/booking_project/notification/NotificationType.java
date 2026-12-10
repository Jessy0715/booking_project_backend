package com.jessy.booking_project.notification;

/** 通知類型。資料庫存 name（大寫），API 輸出小寫。 */
public enum NotificationType {
    BOOKING_APPROVED,
    BOOKING_REJECTED;

    public String value() {
        return name().toLowerCase();
    }
}
