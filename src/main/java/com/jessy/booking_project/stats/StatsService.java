package com.jessy.booking_project.stats;

import com.jessy.booking_project.booking.BookingCountRow;
import com.jessy.booking_project.booking.BookingService;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.booking.TimeSlot;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.stats.dto.BookingTotalsResponse;
import com.jessy.booking_project.stats.dto.DashboardStatsResponse;
import com.jessy.booking_project.stats.dto.RevenueResponse;
import com.jessy.booking_project.stats.dto.RoomStatResponse;
import com.jessy.booking_project.stats.dto.TimeSlotStatResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 後台儀表板統計。沒有自己的 Repository，資料向 booking / room 兩個模組的 Service 拿。
 * 統計口徑見 docs/api-contract.md §5.14。
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final BookingService bookingService;
    private final RoomService roomService;
    private final StatsMapper statsMapper;
    private final Clock clock;

    /**
     * 統計使用日期落在 [from, to]（含頭尾）的有效預約。沒給的那一端，用本月（台北時間）的月初／月底補上。
     *
     * <p>REPEATABLE_READ：兩次查詢要看到同一份快照，
     * 否則中途有人新增或刪除資料，營收可能找不到對應場地的單價。
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardStatsResponse getDashboard(LocalDate from, LocalDate to) {
        YearMonth month = YearMonth.now(clock);
        LocalDate start = from != null ? from : month.atDay(1);
        LocalDate end = to != null ? to : month.atEndOfMonth();
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.INVALID_DATE_RANGE);
        }

        List<BookingCountRow> rows = bookingService.countActiveBookingsBetween(start, end);
        List<Room> rooms = roomService.findAllRooms();

        return new DashboardStatsResponse(
                start.toString(),
                end.toString(),
                totalsOf(rows),
                revenueOf(rows, rooms),
                roomStatsOf(rows, rooms),
                timeSlotStatsOf(rows));
    }

    private BookingTotalsResponse totalsOf(List<BookingCountRow> rows) {
        long pending = countByStatus(rows, BookingStatus.PENDING);
        long approved = countByStatus(rows, BookingStatus.APPROVED);
        return new BookingTotalsResponse(pending + approved, pending, approved);
    }

    private long countByStatus(List<BookingCountRow> rows, BookingStatus status) {
        return rows.stream()
                .filter(row -> row.status() == status)
                .mapToLong(BookingCountRow::count)
                .sum();
    }

    private RevenueResponse revenueOf(List<BookingCountRow> rows, List<Room> rooms) {
        Map<Long, Room> roomsById = rooms.stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        long approved = amountByStatus(rows, BookingStatus.APPROVED, roomsById);
        long pending = amountByStatus(rows, BookingStatus.PENDING, roomsById);

        return new RevenueResponse(approved + pending, approved, pending);
    }

    private long amountByStatus(List<BookingCountRow> rows, BookingStatus status, Map<Long, Room> roomsById) {
        return rows.stream()
                .filter(row -> row.status() == status)
                .mapToLong(row -> row.count() * priceOf(roomsById.get(row.roomId()), row.timeSlot()))
                .sum();
    }

    private long priceOf(Room room, TimeSlot slot) {
        return switch (slot) {
            case MORNING -> room.getPriceMorning();
            case AFTERNOON -> room.getPriceAfternoon();
            case NIGHT -> room.getPriceNight();
        };
    }

    private List<RoomStatResponse> roomStatsOf(List<BookingCountRow> rows, List<Room> rooms) {
        Map<Long, Long> countByRoom = rows.stream().collect(Collectors.groupingBy(
                BookingCountRow::roomId, Collectors.summingLong(BookingCountRow::count)));

        return rooms.stream()
                .map(room -> statsMapper.toRoomStat(room, countByRoom.getOrDefault(room.getId(), 0L)))
                .sorted(Comparator.comparingLong(RoomStatResponse::bookingCount).reversed()
                        .thenComparing(RoomStatResponse::roomId))
                .toList();
    }

    private List<TimeSlotStatResponse> timeSlotStatsOf(List<BookingCountRow> rows) {
        Map<TimeSlot, Long> countBySlot = rows.stream().collect(Collectors.groupingBy(
                BookingCountRow::timeSlot, Collectors.summingLong(BookingCountRow::count)));

        // 以 enum 為準而不是查詢結果：沒人約的時段也要回 0，圖表才不會缺一根
        return Arrays.stream(TimeSlot.values())
                .map(slot -> statsMapper.toTimeSlotStat(slot, countBySlot.getOrDefault(slot, 0L)))
                .toList();
    }
}
