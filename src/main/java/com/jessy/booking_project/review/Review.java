package com.jessy.booking_project.review;

import com.jessy.booking_project.room.Room;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * 對預約的評價。對應資料表 reviews。
 *
 * <p>booking_id 唯一：一筆預約只能評價一次，由資料庫擋。
 * booking_id 刻意不做外鍵：預約是軟刪除，Demo 重置又會整表清空，外鍵會讓兩者互相卡住。
 * 場地被刪時連帶刪除評價（ON DELETE CASCADE）。
 */
@Entity
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_review_booking", columnNames = "booking_id"))
@Getter
@Setter
@NoArgsConstructor
public class Review {

    /** 評語長度上限，欄位定義與 Request 驗證共用。 */
    public static final int CONTENT_MAX_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Room room;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 評價當下的預約人名稱快照，列表不必再 join 使用者。 */
    @Column(name = "user_name", nullable = false)
    private String userName;

    @Column(nullable = false)
    private int rating;

    @Column(name = "content", nullable = false, length = CONTENT_MAX_LENGTH)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
