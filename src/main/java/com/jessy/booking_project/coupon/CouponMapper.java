package com.jessy.booking_project.coupon;

import com.jessy.booking_project.coupon.dto.CouponResponse;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
public class CouponMapper {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public CouponResponse toResponse(Coupon coupon) {
        return new CouponResponse(
                coupon.getId(),
                coupon.getCode(),
                coupon.getType().value(),
                coupon.getDiscountValue(),
                coupon.getMaxUses(),
                coupon.getUsedCount(),
                format(coupon.getExpiresAt()),
                format(coupon.getCreatedAt()));
    }

    /** 契約時間格式一律 UTC。格式不合法時由 DateTimeParseException 往上拋，Service 轉成中文錯誤。 */
    public Instant parseTime(String text) {
        return LocalDateTime.parse(text, TIME_FORMAT).toInstant(ZoneOffset.UTC);
    }

    private String format(Instant instant) {
        return TIME_FORMAT.format(instant.atOffset(ZoneOffset.UTC));
    }
}
