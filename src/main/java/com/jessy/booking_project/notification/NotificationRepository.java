package com.jessy.booking_project.notification;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** 我的通知，新的在前。一次 join 撈出預約與場地（算 googleCalendarUrl 要用），沒有 N+1。 */
    @Query("""
            SELECT n FROM Notification n
            JOIN FETCH n.booking b
            JOIN FETCH b.room
            WHERE n.userId = :userId
            ORDER BY n.createdAt DESC, n.id DESC
            """)
    List<Notification> findLatestByUserId(@Param("userId") Long userId, Pageable pageable);

    long countByUserIdAndReadFalse(Long userId);

    /** 只更新屬於自己的那筆；已讀再標一次仍算命中（冪等）。@return 0 = 不存在或不是自己的 */
    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.id = :id AND n.userId = :userId")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.userId = :userId AND n.read = false")
    int markAllRead(@Param("userId") Long userId);
}
