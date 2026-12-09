package com.jessy.booking_project.review;

import com.jessy.booking_project.booking.Booking;
import com.jessy.booking_project.booking.BookingRepository;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.review.dto.ReviewCreateRequest;
import com.jessy.booking_project.review.dto.ReviewResponse;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.security.AuthPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ReviewService 單元測試：Repository 全部 mock，時間用固定 Clock。 */
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    private static final AuthPrincipal ME = new AuthPrincipal(7L, "jessy", "USER");
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 10);

    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private RoomService roomService;

    private ReviewService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.of("Asia/Taipei")).toInstant(),
                ZoneId.of("Asia/Taipei"));
        service = new ReviewService(reviewRepository, bookingRepository, roomService, new ReviewMapper(), clock);
    }

    private Room room() {
        Room room = new Room();
        room.setId(3L);
        return room;
    }

    private Booking booking(Long userId, BookingStatus status, LocalDate date) {
        return Booking.builder().id(12L).room(room()).userId(userId).userName("jessy")
                .bookingDate(date).status(status).build();
    }

    private Review savedReview() {
        Review review = new Review();
        review.setId(1L);
        review.setBookingId(12L);
        review.setRoom(room());
        review.setUserId(7L);
        review.setUserName("jessy");
        review.setRating(5);
        review.setContent("很棒");
        review.setCreatedAt(Instant.parse("2026-06-11T00:00:00Z"));
        return review;
    }

    private void assertCode(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(expected);
        verify(reviewRepository, never())
                .insertIfAbsent(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), anyString());
    }

    @Test
    @DisplayName("create：已核准、日期已過、本人 → 寫入並回傳評價")
    void create_whenApprovedPastAndOwner_savesReview() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.APPROVED, TODAY.minusDays(1))));
        when(reviewRepository.insertIfAbsent(12L, 3L, 7L, "jessy", 5, "很棒")).thenReturn(1);
        when(reviewRepository.findByBookingId(12L)).thenReturn(Optional.of(savedReview()));

        ReviewResponse result = service.create(12L, new ReviewCreateRequest(5, " 很棒 "), ME);

        assertThat(result.rating()).isEqualTo(5);
        assertThat(result.roomId()).isEqualTo(3L);
        assertThat(result.createdAt()).isEqualTo("2026-06-11 00:00:00");
    }

    @Test
    @DisplayName("create：評語沒填時以空字串寫入")
    void create_whenCommentNull_savesEmptyString() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.APPROVED, TODAY.minusDays(1))));
        when(reviewRepository.insertIfAbsent(12L, 3L, 7L, "jessy", 4, "")).thenReturn(1);
        when(reviewRepository.findByBookingId(12L)).thenReturn(Optional.of(savedReview()));

        service.create(12L, new ReviewCreateRequest(4, null), ME);

        verify(reviewRepository).insertIfAbsent(12L, 3L, 7L, "jessy", 4, "");
    }

    @Test
    @DisplayName("create：預約不存在 → BOOKING_NOT_FOUND")
    void create_whenBookingMissing_throwsBookingNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertCode(() -> service.create(99L, new ReviewCreateRequest(5, null), ME), ErrorCode.BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("create：不是預約本人 → REVIEW_NOT_OWNER")
    void create_whenNotOwner_throwsReviewNotOwner() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(8L, BookingStatus.APPROVED, TODAY.minusDays(1))));

        assertCode(() -> service.create(12L, new ReviewCreateRequest(5, null), ME), ErrorCode.REVIEW_NOT_OWNER);
    }

    @Test
    @DisplayName("create：預約還在審核中 → REVIEW_BOOKING_NOT_APPROVED")
    void create_whenPending_throwsNotApproved() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.PENDING, TODAY.minusDays(1))));

        assertCode(() -> service.create(12L, new ReviewCreateRequest(5, null), ME),
                ErrorCode.REVIEW_BOOKING_NOT_APPROVED);
    }

    @Test
    @DisplayName("create：預約被退回 → REVIEW_BOOKING_NOT_APPROVED")
    void create_whenRejected_throwsNotApproved() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.REJECTED, TODAY.minusDays(1))));

        assertCode(() -> service.create(12L, new ReviewCreateRequest(5, null), ME),
                ErrorCode.REVIEW_BOOKING_NOT_APPROVED);
    }

    @Test
    @DisplayName("create：預約日期是今天（還沒過）→ REVIEW_TOO_EARLY")
    void create_whenBookingToday_throwsTooEarly() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.APPROVED, TODAY)));

        assertCode(() -> service.create(12L, new ReviewCreateRequest(5, null), ME), ErrorCode.REVIEW_TOO_EARLY);
    }

    @Test
    @DisplayName("create：預約日期在未來 → REVIEW_TOO_EARLY")
    void create_whenBookingFuture_throwsTooEarly() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.APPROVED, TODAY.plusDays(3))));

        assertCode(() -> service.create(12L, new ReviewCreateRequest(5, null), ME), ErrorCode.REVIEW_TOO_EARLY);
    }

    @Test
    @DisplayName("create：這筆預約已評價過（insert 回 0，含併發）→ REVIEW_ALREADY_EXISTS")
    void create_whenAlreadyReviewed_throwsAlreadyExists() {
        when(bookingRepository.findById(12L))
                .thenReturn(Optional.of(booking(7L, BookingStatus.APPROVED, TODAY.minusDays(1))));
        when(reviewRepository.insertIfAbsent(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), anyString()))
                .thenReturn(0);

        assertThatThrownBy(() -> service.create(12L, new ReviewCreateRequest(5, null), ME))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.REVIEW_ALREADY_EXISTS);
        verify(reviewRepository, never()).findByBookingId(any());
    }

    @Test
    @DisplayName("listByRoom：場地不存在 → ROOM_NOT_FOUND，且不查評價")
    void listByRoom_whenRoomMissing_throwsRoomNotFound() {
        when(roomService.requireRoom(99L)).thenThrow(new BusinessException(ErrorCode.ROOM_NOT_FOUND));

        assertThatThrownBy(() -> service.listByRoom(99L)).isInstanceOf(BusinessException.class);
        verify(reviewRepository, never()).findByRoom_IdOrderByCreatedAtDescIdDesc(anyLong(), any());
    }
}
