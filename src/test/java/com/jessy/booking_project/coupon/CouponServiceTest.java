package com.jessy.booking_project.coupon;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.coupon.dto.CouponCreateRequest;
import com.jessy.booking_project.coupon.dto.CouponResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant FUTURE = Instant.parse("2026-12-31T00:00:00Z");
    private static final Long COUPON_ID = 5L;

    @Mock
    private CouponRepository couponRepository;

    private CouponService service;

    @BeforeEach
    void setUp() {
        service = new CouponService(couponRepository, new CouponMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Coupon coupon(CouponType type, int value, int maxUses, int usedCount, Instant expiresAt) {
        Coupon c = new Coupon();
        c.setId(COUPON_ID);
        c.setCode("SPRING20");
        c.setType(type);
        c.setDiscountValue(value);
        c.setMaxUses(maxUses);
        c.setUsedCount(usedCount);
        c.setExpiresAt(expiresAt);
        c.setCreatedAt(NOW);
        return c;
    }

    private CouponCreateRequest createRequest(String type, int value, String expiresAt) {
        return new CouponCreateRequest("spring20", type, value, 10, expiresAt);
    }

    // ---------- create ----------

    @Test
    @DisplayName("create：正常 → 代碼轉大寫寫入並回傳")
    void create_whenValid_insertsUppercaseCode() {
        when(couponRepository.insertIfAbsent("SPRING20", "PERCENT", 20, 10, FUTURE)).thenReturn(1);
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.PERCENT, 20, 10, 0, FUTURE)));

        CouponResponse response = service.create(createRequest("percent", 20, "2026-12-31 00:00:00"));

        assertThat(response.code()).isEqualTo("SPRING20");
        assertThat(response.type()).isEqualTo("percent");
        assertThat(response.expiresAt()).isEqualTo("2026-12-31 00:00:00");
    }

    @Test
    @DisplayName("create：代碼已存在 → COUPON_CODE_DUPLICATE")
    void create_whenDuplicate_throwsDuplicate() {
        when(couponRepository.insertIfAbsent(anyString(), anyString(), anyInt(), anyInt(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.create(createRequest("fixed", 100, "2026-12-31 00:00:00")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_CODE_DUPLICATE));
    }

    @Test
    @DisplayName("create：百分比超過 100 → COUPON_VALUE_INVALID 且不寫入")
    void create_whenPercentOver100_throwsValueInvalid() {
        assertThatThrownBy(() -> service.create(createRequest("percent", 101, "2026-12-31 00:00:00")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_VALUE_INVALID));
        verify(couponRepository, never()).insertIfAbsent(anyString(), anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("create：到期時間早於現在 → COUPON_EXPIRES_INVALID")
    void create_whenExpiresInPast_throwsExpiresInvalid() {
        assertThatThrownBy(() -> service.create(createRequest("fixed", 100, "2026-12-01 00:00:00")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_EXPIRES_INVALID));
    }

    @Test
    @DisplayName("create：不存在的日期（月份 13）→ COUPON_EXPIRES_INVALID，不是 500")
    void create_whenDateUnparseable_throwsExpiresInvalid() {
        assertThatThrownBy(() -> service.create(createRequest("fixed", 100, "2026-13-45 00:00:00")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_EXPIRES_INVALID));
    }

    // ---------- redeem ----------

    @Test
    @DisplayName("redeem：百分比折扣 → 無條件捨去，並條件式扣一次額度")
    void redeem_percent_roundsDownAndConsumes() {
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.PERCENT, 15, 10, 0, FUTURE)));
        when(couponRepository.consume(COUPON_ID, NOW)).thenReturn(1);

        CouponRedemption result = service.redeem(" spring20 ", 1999);

        assertThat(result.code()).isEqualTo("SPRING20");
        assertThat(result.discountAmount()).isEqualTo(299);
    }

    @Test
    @DisplayName("redeem：定額折扣大於原價 → 折抵金額封頂為原價")
    void redeem_fixedOverPrice_capsAtPrice() {
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.FIXED, 5000, 10, 0, FUTURE)));
        when(couponRepository.consume(COUPON_ID, NOW)).thenReturn(1);

        assertThat(service.redeem("SPRING20", 2000).discountAmount()).isEqualTo(2000);
    }

    @Test
    @DisplayName("redeem：代碼不存在 → COUPON_NOT_FOUND")
    void redeem_whenMissing_throwsNotFound() {
        when(couponRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redeem("nope", 2000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_NOT_FOUND));
    }

    @Test
    @DisplayName("redeem：已過期 → COUPON_EXPIRED 且不扣額度")
    void redeem_whenExpired_throwsExpired() {
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.FIXED, 100, 10, 0, NOW)));

        assertThatThrownBy(() -> service.redeem("SPRING20", 2000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_EXPIRED));
        verify(couponRepository, never()).consume(any(), any());
    }

    @Test
    @DisplayName("redeem：次數已用完 → COUPON_EXHAUSTED 且不扣額度")
    void redeem_whenExhausted_throwsExhausted() {
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.FIXED, 100, 10, 10, FUTURE)));

        assertThatThrownBy(() -> service.redeem("SPRING20", 2000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_EXHAUSTED));
        verify(couponRepository, never()).consume(any(), any());
    }

    @Test
    @DisplayName("redeem：併發搶輸（讀到有額度但條件式 UPDATE 回 0）→ COUPON_EXHAUSTED")
    void redeem_whenLostRace_throwsExhausted() {
        when(couponRepository.findByCode("SPRING20"))
                .thenReturn(Optional.of(coupon(CouponType.FIXED, 100, 10, 9, FUTURE)));
        when(couponRepository.consume(COUPON_ID, NOW)).thenReturn(0);

        assertThatThrownBy(() -> service.redeem("SPRING20", 2000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_EXHAUSTED));
    }
}
