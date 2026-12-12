package com.jessy.booking_project.booking;

/**
 * 時段佔用狀態變動的領域事件。BookingService 在交易內發出，
 * SlotStreamService 於 commit 後才轉成 SSE 推播（交易回滾就不會推出錯誤資訊）。
 *
 * @param roomId   場地 id
 * @param date     日期，yyyy-MM-dd
 * @param timeSlot morning / afternoon / night
 * @param status   booked（被佔用）或 released（釋出）
 */
public record SlotChangedEvent(Long roomId, String date, String timeSlot, String status) {

    public static final String BOOKED = "booked";
    public static final String RELEASED = "released";

    public static SlotChangedEvent booked(Booking booking) {
        return of(booking, BOOKED);
    }

    public static SlotChangedEvent released(Booking booking) {
        return of(booking, RELEASED);
    }

    private static SlotChangedEvent of(Booking booking, String status) {
        return new SlotChangedEvent(
                booking.getRoom().getId(),
                booking.getBookingDate().toString(),
                booking.getTimeSlot().value(),
                status);
    }
}
