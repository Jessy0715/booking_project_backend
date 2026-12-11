package com.jessy.booking_project.booking;

import com.jessy.booking_project.room.Room;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.time.LocalDate;

/** 預約。對應資料表 bookings。
 * Builder 會產生全參的建構子，要靠 AllArgsConstructor 才能build
 *
 * <p>軟刪除：repository.delete() 不會發 DELETE，而是把 deleted_at 蓋上時間；
 * 所有透過 Entity 的查詢（findById、Specification、衍生方法）自動加上 deleted_at IS NULL。
 * Service 層完全不用知道這件事。
*/
@Entity
@Table(name = "bookings")
@SQLDelete(sql = "UPDATE bookings SET deleted_at = NOW() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    /** 退回原因的長度上限，欄位定義與 Request 驗證共用。 */
    public static final int REJECT_REASON_MAX_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * LAZY：撈 Booking 時不會順便撈 Room，要用到 getRoom() 才查。
     * 這正是 N+1 的來源 —— 10 筆預約各自去查一次 Room。
     * 一間 Room 有多筆 Booking
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    /** 可為 null：舊版允許未登入預約。不做 @ManyToOne User，跟舊 schema 一樣只存 id。 */
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "user_name", nullable = false)
    private String userName;

    /** ⚠️ date 是 PostgreSQL 型別名，欄位改名。 */
    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    /** STRING 不是 ORDINAL：存 "MORNING" 而不是 0，enum 順序改了資料也不會錯位。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "time_slot", nullable = false, length = 20)
    private TimeSlot timeSlot;

    @Column(nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    /**
     * 退回原因，只有 REJECTED 會有值。
     * 必須可為 null：ddl-auto 對已有資料的表加 NOT NULL 欄位會失敗，舊的退回紀錄也沒有原因。
     */
    @Column(name = "reject_reason", length = REJECT_REASON_MAX_LENGTH)
    private String rejectReason;

    /** 使用的優惠碼，沒用優惠碼或舊資料為 null。新增的欄位一律可為 null，ddl-auto 才能加到已有資料的表。 */
    @Column(name = "coupon_code", length = 32)
    private String couponCode;

    /** 使用優惠碼當下的原價快照（場地之後調價不影響已建立的預約），沒用優惠碼為 null。 */
    @Column(name = "original_price")
    private Integer originalPrice;

    @Column(name = "discount_amount")
    private Integer discountAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** null = 有效；有值 = 已取消（何時取消）。只由 @SQLDelete 寫入，程式碼不直接 set。 */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    // PrePersist 用法在於 Hibernate 在送出 INSERT 之前，會先呼叫這個方法。
    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = BookingStatus.PENDING;
        }
        if (reason == null) {
            reason = "";
        }
        if (userName == null) {
            userName = "";
        }
    }
}
