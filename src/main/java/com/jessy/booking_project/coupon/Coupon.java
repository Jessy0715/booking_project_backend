package com.jessy.booking_project.coupon;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * 優惠碼。對應資料表 coupons。
 *
 * <p>code 唯一（一律大寫存放），由資料庫約束擋重複。
 * usedCount 只能透過 {@code CouponRepository.consume} 的條件式 UPDATE 遞增，
 * 不在程式裡「讀出來加一再存」，否則兩個併發請求會超賣。
 */
@Entity
@Table(name = "coupons",
        uniqueConstraints = @UniqueConstraint(name = "uk_coupon_code", columnNames = "code"))
@Getter
@Setter
@NoArgsConstructor
public class Coupon {

    public static final int CODE_MIN_LENGTH = 3;
    public static final int CODE_MAX_LENGTH = 32;
    public static final int PERCENT_MAX = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = CODE_MAX_LENGTH, updatable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CouponType type;

    @Column(name = "discount_value", nullable = false)
    private int discountValue;

    @Column(name = "max_uses", nullable = false)
    private int maxUses;

    @Column(name = "used_count", nullable = false)
    private int usedCount;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** 依原價算折抵金額：打折無條件捨去，定額不會折到負數。 */
    public int discountFor(int price) {
        long discount = type == CouponType.PERCENT
                ? (long) price * discountValue / PERCENT_MAX
                : discountValue;
        return (int) Math.min(discount, price);
    }

    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public boolean isExhausted() {
        return usedCount >= maxUses;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
