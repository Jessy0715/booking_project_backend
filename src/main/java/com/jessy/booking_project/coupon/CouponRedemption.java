package com.jessy.booking_project.coupon;

/** 一次成功的優惠碼折抵結果，給預約模組寫進預約紀錄。 */
public record CouponRedemption(String code, int discountAmount) {
}
