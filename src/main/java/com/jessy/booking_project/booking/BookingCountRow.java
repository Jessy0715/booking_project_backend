package com.jessy.booking_project.booking;

/**
 * 依「場地 + 時段 + 狀態」分組的預約筆數。
 *
 * <p>資料庫彙總的結果，只在後端模組間傳遞，不是對外的 Response。
 * 保留三個維度，是為了讓一次查詢就能算出各種統計與營收（單價取決於場地與時段）。
 */
public record BookingCountRow(Long roomId, TimeSlot timeSlot, BookingStatus status, long count) {
}
