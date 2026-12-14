package com.jessy.booking_project.review;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    /**
     * 新增評價，同一筆預約已有評價就什麼都不做。
     *
     * <p>用 ON CONFLICT 讓資料庫判斷重複：兩個請求同時進來，只有一個會插入成功，
     * 另一個回 0，不會噴唯一約束例外（例外會把外層交易標成 rollback-only）。
     *
     * @return 1 = 新增；0 = 這筆預約已經評價過
     */
    @Modifying
    @Query(value = """
            INSERT INTO reviews (booking_id, room_id, user_id, user_name, rating, content, created_at)
            VALUES (:bookingId, :roomId, :userId, :userName, :rating, :content, NOW())
            ON CONFLICT (booking_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("bookingId") Long bookingId, @Param("roomId") Long roomId,
                       @Param("userId") Long userId, @Param("userName") String userName,
                       @Param("rating") int rating, @Param("content") String content);

    Optional<Review> findByBookingId(Long bookingId);

    boolean existsByBookingId(Long bookingId);

    /** 這批預約中已評價的 id（列表頁 1 次查詢，不是每筆 1 次）。 */
    @Query("SELECT r.bookingId FROM Review r WHERE r.bookingId IN :bookingIds")
    Set<Long> findReviewedBookingIds(@Param("bookingIds") Collection<Long> bookingIds);

    /** 某場地的評價，新的在前。用 Pageable 限制筆數；mapper 不碰 room，所以不會 N+1。 */
    List<Review> findByRoom_IdOrderByCreatedAtDescIdDesc(Long roomId, Pageable pageable);

    /** 一次算出多間場地的平均星等與則數（列表頁 1 次查詢，不是每間 1 次）。 */
    @Query("""
            SELECT new com.jessy.booking_project.review.RoomRatingRow(r.room.id, AVG(r.rating), COUNT(r))
            FROM Review r
            WHERE r.room.id IN :roomIds
            GROUP BY r.room.id
            """)
    List<RoomRatingRow> summarizeByRoomIds(@Param("roomIds") Collection<Long> roomIds);
}
