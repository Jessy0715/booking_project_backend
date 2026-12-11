package com.jessy.booking_project.coupon;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    /**
     * 新增優惠碼，代碼已存在就什麼都不做。
     *
     * <p>用 ON CONFLICT 讓資料庫判斷重複：兩個 admin 同時建同一組代碼，只有一個成功，
     * 另一個回 0，不會噴唯一約束例外（GlobalExceptionHandler 會把它誤報成時段衝突）。
     *
     * @return 1 = 新增；0 = 代碼已存在
     */
    @Modifying
    @Query(value = """
            INSERT INTO coupons (code, type, discount_value, max_uses, used_count, expires_at, created_at)
            VALUES (:code, :type, :discountValue, :maxUses, 0, :expiresAt, NOW())
            ON CONFLICT (code) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("code") String code, @Param("type") String type,
                       @Param("discountValue") int discountValue, @Param("maxUses") int maxUses,
                       @Param("expiresAt") Instant expiresAt);

    /**
     * 條件式遞增使用次數：「未用完且未過期」寫在同一句 UPDATE 裡，由資料庫鎖住該列，
     * 併發時最多只有 maxUses 個請求拿到 1，其餘回 0。
     *
     * @return 1 = 取得一次使用額度；0 = 已用完或已過期
     */
    @Modifying
    @Query("""
            UPDATE Coupon c SET c.usedCount = c.usedCount + 1
            WHERE c.id = :id AND c.usedCount < c.maxUses AND c.expiresAt > :now
            """)
    int consume(@Param("id") Long id, @Param("now") Instant now);

    Optional<Coupon> findByCode(String code);

    /** 後台列表：新的在前，用 Pageable 限制筆數。 */
    @Query("SELECT c FROM Coupon c ORDER BY c.createdAt DESC, c.id DESC")
    List<Coupon> findLatest(Pageable pageable);
}
