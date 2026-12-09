package com.jessy.booking_project.review;

/** 單一場地的評價彙總（資料庫分組算出來的，不經過 Entity）。 */
public record RoomRatingRow(Long roomId, Double average, Long count) {
}
