package com.jessy.booking_project.coupon;

/** 優惠碼折扣方式。DB 存 name（PERCENT），API 用 value（percent）。 */
public enum CouponType {
    /** 打折：value 為折抵的百分比（1–100），例如 20 = 折 20%。 */
    PERCENT("percent"),
    /** 定額：value 為折抵的金額，不會折到低於 0。 */
    FIXED("fixed");

    private final String value;

    CouponType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static CouponType fromValue(String value) {
        for (CouponType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("type 必須是 percent / fixed");
    }
}
