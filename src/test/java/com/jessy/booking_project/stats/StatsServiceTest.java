package com.jessy.booking_project.stats;

import com.jessy.booking_project.booking.BookingCountRow;
import com.jessy.booking_project.booking.BookingService;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.booking.TimeSlot;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.config.ClockConfig;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.stats.dto.BookingTotalsResponse;
import com.jessy.booking_project.stats.dto.DashboardStatsResponse;
import com.jessy.booking_project.stats.dto.RevenueResponse;
import com.jessy.booking_project.stats.dto.RoomStatResponse;
import com.jessy.booking_project.stats.dto.TimeSlotStatResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** StatsService 單元測試：兩個模組的 Service 用 mock，時間固定。 */
@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    private static final Instant MID_NOVEMBER = Instant.parse("2026-11-15T04:00:00Z");
    private static final LocalDate NOV_FIRST = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_LAST = LocalDate.of(2026, 11, 30);

    @Mock
    private BookingService bookingService;
    @Mock
    private RoomService roomService;

    private StatsService serviceAt(Instant now) {
        Clock clock = Clock.fixed(now, ClockConfig.BUSINESS_ZONE);
        return new StatsService(bookingService, roomService, new StatsMapper(), clock);
    }

    private static Room room(long id) {
        return Room.builder()
                .id(id)
                .title("棚 " + id)
                .priceMorning(1000)
                .priceAfternoon(2000)
                .priceNight(3000)
                .build();
    }

    private static BookingCountRow row(long roomId, TimeSlot slot, BookingStatus status, long count) {
        return new BookingCountRow(roomId, slot, status, count);
    }

    /** 不帶期間（預設本月），期間內的分組筆數為 rows。 */
    private DashboardStatsResponse dashboard(List<BookingCountRow> rows, List<Room> rooms) {
        when(bookingService.countActiveBookingsBetween(NOV_FIRST, NOV_LAST)).thenReturn(rows);
        when(roomService.findAllRooms()).thenReturn(rooms);
        return serviceAt(MID_NOVEMBER).getDashboard(null, null);
    }

    @Test
    @DisplayName("總筆數依狀態拆成審核中與已核准")
    void getDashboard_totalsSplitByStatus() {
        DashboardStatsResponse result = dashboard(
                List.of(row(1, TimeSlot.MORNING, BookingStatus.PENDING, 2),
                        row(1, TimeSlot.NIGHT, BookingStatus.APPROVED, 3),
                        row(2, TimeSlot.MORNING, BookingStatus.APPROVED, 4)),
                List.of(room(1), room(2)));

        assertThat(result.bookings()).isEqualTo(new BookingTotalsResponse(9, 2, 7));
    }

    @Test
    @DisplayName("營收依時段單價乘筆數，並拆成已核准與審核中")
    void getDashboard_revenueUsesSlotPriceTimesCount() {
        DashboardStatsResponse result = dashboard(
                List.of(row(1, TimeSlot.MORNING, BookingStatus.APPROVED, 2),
                        row(1, TimeSlot.AFTERNOON, BookingStatus.APPROVED, 1),
                        row(1, TimeSlot.NIGHT, BookingStatus.PENDING, 1)),
                List.of(room(1)));

        assertThat(result.revenue()).isEqualTo(new RevenueResponse(7000, 4000, 3000));
    }

    @Test
    @DisplayName("場地依預約數由多到少，同數依 id，沒人約的場地回 0")
    void getDashboard_roomsSortedByCountThenIdIncludingZero() {
        DashboardStatsResponse result = dashboard(
                List.of(row(3, TimeSlot.MORNING, BookingStatus.PENDING, 1),
                        row(3, TimeSlot.NIGHT, BookingStatus.APPROVED, 1)),
                List.of(room(1), room(2), room(3)));

        assertThat(result.rooms()).containsExactly(
                new RoomStatResponse(3L, "棚 3", 2),
                new RoomStatResponse(1L, "棚 1", 0),
                new RoomStatResponse(2L, "棚 2", 0));
    }

    @Test
    @DisplayName("時段熱門度跨場地與狀態加總，固定三筆且依早午晚排序")
    void getDashboard_timeSlotsAlwaysThreeInFixedOrder() {
        DashboardStatsResponse result = dashboard(
                List.of(row(1, TimeSlot.NIGHT, BookingStatus.PENDING, 1),
                        row(2, TimeSlot.NIGHT, BookingStatus.APPROVED, 2),
                        row(1, TimeSlot.MORNING, BookingStatus.APPROVED, 1)),
                List.of(room(1), room(2)));

        assertThat(result.timeSlots()).containsExactly(
                new TimeSlotStatResponse("morning", 1),
                new TimeSlotStatResponse("afternoon", 0),
                new TimeSlotStatResponse("night", 3));
    }

    @Test
    @DisplayName("完全沒有預約時所有數字為 0")
    void getDashboard_whenNoBookings_returnsZeros() {
        DashboardStatsResponse result = dashboard(List.of(), List.of());

        assertThat(result).isEqualTo(new DashboardStatsResponse(
                "2026-11-01",
                "2026-11-30",
                new BookingTotalsResponse(0, 0, 0),
                new RevenueResponse(0, 0, 0),
                List.of(),
                List.of(new TimeSlotStatResponse("morning", 0),
                        new TimeSlotStatResponse("afternoon", 0),
                        new TimeSlotStatResponse("night", 0))));
    }

    @Test
    @DisplayName("UTC 還在 11 月底、台北已是 12 月時，統計 12 月整月")
    void getDashboard_monthFollowsTaipeiTime() {
        // 台北時間 2026-12-01 00:30
        serviceAt(Instant.parse("2026-11-30T16:30:00Z")).getDashboard(null, null);

        verify(bookingService).countActiveBookingsBetween(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    }

    @Test
    @DisplayName("查詢失敗時例外原樣往外丟，不回傳假的 0")
    void getDashboard_whenQueryFails_propagatesException() {
        RuntimeException failure = new IllegalStateException("db down");
        when(bookingService.countActiveBookingsBetween(NOV_FIRST, NOV_LAST)).thenThrow(failure);

        assertThatThrownBy(() -> serviceAt(MID_NOVEMBER).getDashboard(null, null)).isSameAs(failure);
    }

    @Test
    @DisplayName("有給期間時照給的查詢，並在回應帶回期間")
    void getDashboard_withRange_queriesThatRange() {
        LocalDate from = LocalDate.of(2026, 10, 5);
        LocalDate to = LocalDate.of(2026, 12, 20);
        when(bookingService.countActiveBookingsBetween(from, to)).thenReturn(List.of());
        when(roomService.findAllRooms()).thenReturn(List.of());

        DashboardStatsResponse result = serviceAt(MID_NOVEMBER).getDashboard(from, to);

        assertThat(result.from()).isEqualTo("2026-10-05");
        assertThat(result.to()).isEqualTo("2026-12-20");
    }

    @Test
    @DisplayName("只給一端時，另一端用本月月初／月底補")
    void getDashboard_withOneSide_fillsOtherWithCurrentMonth() {
        serviceAt(MID_NOVEMBER).getDashboard(LocalDate.of(2026, 11, 10), null);
        serviceAt(MID_NOVEMBER).getDashboard(null, LocalDate.of(2026, 11, 20));

        verify(bookingService).countActiveBookingsBetween(LocalDate.of(2026, 11, 10), NOV_LAST);
        verify(bookingService).countActiveBookingsBetween(NOV_FIRST, LocalDate.of(2026, 11, 20));
    }

    @Test
    @DisplayName("起始日晚於結束日時丟 INVALID_DATE_RANGE，不查資料庫")
    void getDashboard_whenFromAfterTo_throws() {
        assertThatThrownBy(() -> serviceAt(MID_NOVEMBER)
                .getDashboard(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 10)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCode.INVALID_DATE_RANGE);
        verifyNoInteractions(bookingService);
    }
}
