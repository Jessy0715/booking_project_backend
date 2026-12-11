package com.jessy.booking_project.coupon;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.coupon.dto.CouponCreateRequest;
import com.jessy.booking_project.coupon.dto.CouponResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** 優惠碼：後台建立／列出，以及預約時的驗證與折抵（redeem）。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    /** 後台列表的筆數上限，沒有分頁時防止一次撈全表。 */
    static final int MAX_LIST_SIZE = 200;

    private final CouponRepository couponRepository;
    private final CouponMapper couponMapper;
    private final Clock clock;

    @Transactional
    public CouponResponse create(CouponCreateRequest request) {
        CouponType type = CouponType.fromValue(request.type());
        if (type == CouponType.PERCENT && request.value() > Coupon.PERCENT_MAX) {
            throw new BusinessException(ErrorCode.COUPON_VALUE_INVALID);
        }
        Instant expiresAt = parseFutureTime(request.expiresAt());
        String code = normalize(request.code());

        // 重複代碼交給資料庫唯一約束判斷：先查再寫擋不住兩個同時進來的請求
        int inserted = couponRepository.insertIfAbsent(
                code, type.name(), request.value(), request.maxUses(), expiresAt);
        if (inserted == 0) {
            throw new BusinessException(ErrorCode.COUPON_CODE_DUPLICATE);
        }

        Coupon saved = couponRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));
        log.info("優惠碼建立：code={}, type={}, value={}, maxUses={}", code, type, request.value(), request.maxUses());
        return couponMapper.toResponse(saved);
    }

    /** 後台列表：新的在前。 */
    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        return couponRepository.findLatest(PageRequest.of(0, MAX_LIST_SIZE)).stream()
                .map(couponMapper::toResponse)
                .toList();
    }

    /**
     * 預約時使用優惠碼：驗證後原子地扣掉一次使用額度，回傳折抵金額。
     *
     * <p>必須在預約建立的同一個交易內呼叫：預約寫入失敗（例如時段撞唯一索引）時，
     * 額度的遞增會一起回滾，不會白白用掉一次。
     */
    @Transactional
    public CouponRedemption redeem(String rawCode, int originalPrice) {
        Instant now = Instant.now(clock);
        Coupon coupon = couponRepository.findByCode(normalize(rawCode))
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_NOT_FOUND));
        if (coupon.isExpiredAt(now)) {
            throw new BusinessException(ErrorCode.COUPON_EXPIRED);
        }
        if (coupon.isExhausted()) {
            throw new BusinessException(ErrorCode.COUPON_EXHAUSTED);
        }

        // 上面的檢查只是快速失敗；真正的把關是這句條件式 UPDATE，併發時搶輸的回 0
        if (couponRepository.consume(coupon.getId(), now) == 0) {
            throw new BusinessException(ErrorCode.COUPON_EXHAUSTED);
        }
        log.info("優惠碼使用：code={}", coupon.getCode());
        return new CouponRedemption(coupon.getCode(), coupon.discountFor(originalPrice));
    }

    private String normalize(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    private Instant parseFutureTime(String text) {
        try {
            Instant time = couponMapper.parseTime(text);
            if (!time.isAfter(Instant.now(clock))) {
                throw new BusinessException(ErrorCode.COUPON_EXPIRES_INVALID);
            }
            return time;
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.COUPON_EXPIRES_INVALID);
        }
    }
}
