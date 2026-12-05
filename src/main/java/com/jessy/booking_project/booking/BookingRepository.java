package com.jessy.booking_project.booking;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 多了 JpaSpecificationExecutor：提供 findAll(Specification, Sort)，
 * 讓「三個可選條件任意組合」不用寫 8 個方法。
 */
public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

    /**
     * 找同棚同天同時段、狀態在指定集合內的第一筆。
     * Room_Id 的底線 = 走關聯 room 的 id，不會載入整個 Room。
     * findFirstBy Room_Id And BookingDate And TimeSlot And StatusIn
     * │   │       │       │   │           │   │        │   │
     * │   │       │       │   │           │   │        │   └─ IN (...)：值在集合裡
     * │   │       │       │   │           │   │        └─ 欄位 status
     * │   │       │       │   │           │   └─ AND
     * │   │       │       │   │           └─ 欄位 timeSlot
     * │   │       │       │   └─ AND
     * │   │       │       └─ 欄位 bookingDate
     * │   │       └─ 走關聯 room，取它的 id（底線 = 進入關聯物件）
     * │   └─ 條件開始
     * └─ 只取第一筆（回 Optional）
     */
    Optional<Booking> findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
            Long roomId, LocalDate bookingDate, TimeSlot timeSlot, Collection<BookingStatus> statuses);

    /** 單筆預約連同場地一次撈回（行事曆內容要用場地名稱），省掉 LAZY 的第二次查詢。 */
    @EntityGraph(attributePaths = "room")
    Optional<Booking> findWithRoomById(Long id);

    /** 某棚某天所有有效預約（不分時段）。一次查完，Service 再分到三個時段 —— 舊版是查三次。 */
    List<Booking> findByRoom_IdAndBookingDateAndStatusIn(
            Long roomId, LocalDate bookingDate, Collection<BookingStatus> statuses);

    /**
     * 統計用：指定狀態的預約，在資料庫分組計數。
     * JPQL 會套用 @SQLRestriction，已取消（軟刪除）的不會算進去；b.room.id 直接用外鍵，不會 join rooms。
     */
    @Query("""
            SELECT new com.jessy.booking_project.booking.BookingCountRow(
                b.room.id, b.timeSlot, b.status, COUNT(b))
            FROM Booking b
            WHERE b.status IN :statuses
            GROUP BY b.room.id, b.timeSlot, b.status
            """)
    List<BookingCountRow> countGrouped(@Param("statuses") Collection<BookingStatus> statuses);

    /** 同 {@link #countGrouped}，但只算使用日期落在 [from, to]（含頭尾）的預約。 */
    @Query("""
            SELECT new com.jessy.booking_project.booking.BookingCountRow(
                b.room.id, b.timeSlot, b.status, COUNT(b))
            FROM Booking b
            WHERE b.status IN :statuses AND b.bookingDate BETWEEN :from AND :to
            GROUP BY b.room.id, b.timeSlot, b.status
            """)
    List<BookingCountRow> countGroupedByBookingDateBetween(
            @Param("statuses") Collection<BookingStatus> statuses,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    /**
     * 真正從資料表刪光，包含已軟刪除的。只給 Demo 站每日重置用。
     *
     * <p>不能用 {@code deleteAll()}：Entity 上的 @SQLDelete 會把它變成 UPDATE（軟刪除），
     * @SQLRestriction 又讓它看不見已軟刪除的資料 —— 兩者疊起來永遠清不乾淨。
     * 原生 SQL 完全繞過 Hibernate 的這兩層。
     */
    @Modifying
    @Query(value = "DELETE FROM bookings", nativeQuery = true)
    int hardDeleteAll();
}
