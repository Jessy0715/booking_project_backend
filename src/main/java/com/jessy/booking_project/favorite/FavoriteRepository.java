package com.jessy.booking_project.favorite;

import com.jessy.booking_project.room.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    /**
     * 加入收藏，已存在就什麼都不做。
     *
     * <p>用 ON CONFLICT 讓資料庫判斷重複：兩個請求同時進來也不會有一個噴唯一約束例外
     * （例外會把外層交易標成 rollback-only）。
     *
     * @return 1 = 新增；0 = 本來就收藏過
     */
    @Modifying
    @Query(value = """
            INSERT INTO favorites (user_id, room_id, created_at)
            VALUES (:userId, :roomId, NOW())
            ON CONFLICT (user_id, room_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("roomId") Long roomId);

    /** @return 刪掉幾筆（0 = 本來就沒收藏） */
    @Modifying
    @Query("DELETE FROM Favorite f WHERE f.userId = :userId AND f.room.id = :roomId")
    int deleteByUserIdAndRoomId(@Param("userId") Long userId, @Param("roomId") Long roomId);

    /** 我收藏的場地，最近收藏的在前。一次 join 撈完，沒有 N+1。 */
    @Query("""
            SELECT f.room FROM Favorite f
            WHERE f.userId = :userId
            ORDER BY f.createdAt DESC, f.id DESC
            """)
    List<Room> findRoomsByUserId(@Param("userId") Long userId);
}
