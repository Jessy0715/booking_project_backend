package com.jessy.booking_project.booking;

import com.jessy.booking_project.booking.dto.BookingCreateRequest;
import com.jessy.booking_project.booking.dto.BookingResponse;
import com.jessy.booking_project.booking.dto.BookingReviewRequest;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.coupon.CouponRedemption;
import com.jessy.booking_project.coupon.CouponService;
import com.jessy.booking_project.notification.NotificationService;
import com.jessy.booking_project.review.ReviewRepository;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.security.AuthPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** BookingService 單元測試：Repository 與 RoomService 全部 mock，Mapper 用真的（純轉換、無依賴）。 */
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final Long ROOM_ID = 1L;
    private static final Long BOOKING_ID = 10L;
    private static final Long OWNER_UID = 100L;
    private static final Long OTHER_UID = 200L;
    private static final LocalDate DATE = LocalDate.of(2026, 9, 15);

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private RoomService roomService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private CouponService couponService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private ReviewRepository reviewRepository;

    private BookingService service;
    private Room room;

    @BeforeEach
    void setUp() {
        BookingCalendarMapper calendarMapper = new BookingCalendarMapper();
        service = new BookingService(bookingRepository, roomService,
                new BookingMapper(calendarMapper), calendarMapper, notificationService, couponService, eventPublisher, reviewRepository);
        room =new Room();
        room.setId(ROOM_ID);
        room.setTitle("A 棚");
        room.setPriceMorning(2000);
    }

    private BookingCreateRequest createRequest() {
        return createRequest(null);
    }

    private BookingCreateRequest createRequest(String couponCode) {
        return new BookingCreateRequest(ROOM_ID, "王小明", DATE, "morning", "商品拍攝", couponCode);
    }

    private Booking booking(BookingStatus status, Long userId) {
        return Booking.builder()
                .id(BOOKING_ID)
                .room(room)
                .userId(userId)
                .userName("王小明")
                .bookingDate(DATE)
                .timeSlot(TimeSlot.MORNING)
                .reason("商品拍攝")
                .status(status)
                .createdAt(Instant.parse("2026-09-01T00:00:00Z"))
                .build();
    }

    private AuthPrincipal user(Long uid) {
        return new AuthPrincipal(uid, "user" + uid, "user");
    }

    private AuthPrincipal admin() {
        return new AuthPrincipal(1L, "admin", "admin");
    }

    // ---------- 統計口徑 ----------

    @Test
    @DisplayName("統計只查 pending 與 approved，rejected 不計入")
    void countActiveBookings_queriesOnlyPendingAndApproved() {
        service.countActiveBookings();

        verify(bookingRepository).countGrouped(List.of(BookingStatus.PENDING, BookingStatus.APPROVED));
    }

    // ---------- 行事曆下載 ----------

    @Test
    @DisplayName("getCalendarFile：本人下載自己的預約 → 回 .ics 檔")
    void getCalendarFile_whenOwner_returnsFile() {
        when(bookingRepository.findWithRoomById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThat(service.getCalendarFile(BOOKING_ID, user(OWNER_UID)).fileName())
                .isEqualTo("booking-10.ics");
    }

    @Test
    @DisplayName("getCalendarFile：admin 可下載別人的預約")
    void getCalendarFile_whenAdmin_returnsFile() {
        when(bookingRepository.findWithRoomById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThat(service.getCalendarFile(BOOKING_ID, admin()).content())
                .startsWith("BEGIN:VCALENDAR");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 100L)
    @DisplayName("getCalendarFile：別人的預約或沒有擁有者的舊資料 → BOOKING_CALENDAR_NOT_OWNER")
    void getCalendarFile_whenNotOwner_throwsNotOwner(Long bookingUserId) {
        when(bookingRepository.findWithRoomById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, bookingUserId)));

        assertThatThrownBy(() -> service.getCalendarFile(BOOKING_ID, user(OTHER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_CALENDAR_NOT_OWNER));
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "REJECTED"})
    @DisplayName("getCalendarFile：審核中或已拒絕 → BOOKING_CALENDAR_NOT_APPROVED")
    void getCalendarFile_whenNotApproved_throwsNotApproved(BookingStatus status) {
        when(bookingRepository.findWithRoomById(BOOKING_ID))
                .thenReturn(Optional.of(booking(status, OWNER_UID)));

        assertThatThrownBy(() -> service.getCalendarFile(BOOKING_ID, user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_CALENDAR_NOT_APPROVED));
    }

    @Test
    @DisplayName("getCalendarFile：預約不存在 → BOOKING_NOT_FOUND")
    void getCalendarFile_whenMissing_throwsNotFound() {
        when(bookingRepository.findWithRoomById(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCalendarFile(BOOKING_ID, user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
    }

    // ---------- 時段衝突 ----------

    @Test
    @DisplayName("create：時段已有 approved 預約 → BOOKING_SLOT_APPROVED 且不儲存")
    void create_whenSlotApproved_throwsSlotApproved() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OTHER_UID)));

        assertThatThrownBy(() -> service.create(createRequest(), user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_SLOT_APPROVED));
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("create：時段已有 pending 預約 → BOOKING_SLOT_PENDING 且不儲存")
    void create_whenSlotPending_throwsSlotPending() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OTHER_UID)));

        assertThatThrownBy(() -> service.create(createRequest(), user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_SLOT_PENDING));
        verify(bookingRepository, never()).save(any());
    }

    // ---------- 優惠碼 ----------

    private void givenFreeSlotAndEchoSave() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(BOOKING_ID);
            b.setStatus(BookingStatus.PENDING);
            b.setCreatedAt(Instant.parse("2026-09-01T00:00:00Z"));
            return b;
        });
    }

    @Test
    @DisplayName("create：帶有效優惠碼 → 以場地時段價折抵，回應帶原價、折抵與應付金額")
    void create_withCoupon_appliesDiscount() {
        givenFreeSlotAndEchoSave();
        when(couponService.redeem("SPRING20", 2000)).thenReturn(new CouponRedemption("SPRING20", 400));

        BookingResponse response = service.create(createRequest("SPRING20"), user(OWNER_UID));

        assertThat(response.couponCode()).isEqualTo("SPRING20");
        assertThat(response.originalPrice()).isEqualTo(2000);
        assertThat(response.discountAmount()).isEqualTo(400);
        assertThat(response.finalPrice()).isEqualTo(1600);
    }

    @Test
    @DisplayName("create：沒帶優惠碼 → 不呼叫優惠碼服務，價格欄位為 null")
    void create_withoutCoupon_skipsCoupon() {
        givenFreeSlotAndEchoSave();

        BookingResponse response = service.create(createRequest("  "), user(OWNER_UID));

        verify(couponService, never()).redeem(any(), org.mockito.ArgumentMatchers.anyInt());
        assertThat(response.couponCode()).isNull();
        assertThat(response.finalPrice()).isNull();
    }

    @Test
    @DisplayName("create：優惠碼驗證失敗 → 錯誤往上拋且不儲存預約")
    void create_whenCouponInvalid_throwsAndDoesNotSave() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(couponService.redeem("BAD", 2000))
                .thenThrow(new BusinessException(ErrorCode.COUPON_NOT_FOUND));

        assertThatThrownBy(() -> service.create(createRequest("BAD"), user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.COUPON_NOT_FOUND));
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("create：時段已被占走 → 不驗證也不消耗優惠碼")
    void create_whenSlotTaken_doesNotTouchCoupon() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OTHER_UID)));

        assertThatThrownBy(() -> service.create(createRequest("SPRING20"), user(OWNER_UID)))
                .isInstanceOf(BusinessException.class);
        verify(couponService, never()).redeem(any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("create：時段空閒 → 以 token 的 uid 儲存，狀態回應為 pending")
    void create_whenSlotFree_savesWithTokenUid() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(BOOKING_ID);
            b.setStatus(BookingStatus.PENDING);
            b.setCreatedAt(Instant.parse("2026-09-01T00:00:00Z"));
            return b;
        });

        BookingResponse response = service.create(createRequest(), user(OWNER_UID));

        assertThat(response.id()).isEqualTo(BOOKING_ID);
        assertThat(response.userId()).isEqualTo(OWNER_UID);
        assertThat(response.status()).isEqualTo("pending");
        verify(eventPublisher).publishEvent(new SlotChangedEvent(ROOM_ID, "2026-09-15", "morning", "booked"));
    }

    @Test
    @DisplayName("create：時段已被占 → 不發事件")
    void create_whenSlotTaken_doesNotPublishEvent() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                any(), any(), any(), any()))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OTHER_UID)));

        assertThatThrownBy(() -> service.create(createRequest(), user(OWNER_UID)))
                .isInstanceOf(BusinessException.class);

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("create：衝突檢查只看 pending 與 approved，rejected 不佔時段")
    void create_conflictCheck_onlyQueriesPendingAndApproved() {
        when(roomService.requireRoom(ROOM_ID)).thenReturn(room);
        when(bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                ROOM_ID, DATE, TimeSlot.MORNING,
                List.of(BookingStatus.PENDING, BookingStatus.APPROVED)))
                .thenReturn(Optional.empty());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setStatus(BookingStatus.PENDING);
            b.setCreatedAt(Instant.now());
            return b;
        });

        service.create(createRequest(), user(OWNER_UID));

        verify(bookingRepository).save(any(Booking.class));
    }

    // ---------- 狀態機：只有 pending 能審核 ----------

    @Test
    @DisplayName("review：pending 核准 → 狀態變 approved")
    void review_whenPending_approves() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        BookingResponse response = service.review(
                BOOKING_ID, new BookingReviewRequest("approved", null), admin());

        assertThat(response.status()).isEqualTo("approved");
        assertThat(pending.getStatus()).isEqualTo(BookingStatus.APPROVED);
    }

    @Test
    @DisplayName("review：pending 退回 → 狀態變 rejected")
    void review_whenPending_rejects() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        BookingResponse response = service.review(
                BOOKING_ID, new BookingReviewRequest("rejected", "場地維修"), admin());

        assertThat(response.status()).isEqualTo("rejected");
        verify(notificationService).notifyBookingReviewed(pending);
        verify(eventPublisher).publishEvent(new SlotChangedEvent(ROOM_ID, "2026-09-15", "morning", "released"));
    }

    @Test
    @DisplayName("review：核准 → 時段仍被佔用，不發事件")
    void review_whenApproved_doesNotPublishEvent() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OWNER_UID)));

        service.review(BOOKING_ID, new BookingReviewRequest("approved", null), admin());

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("review：已審核過 → 不產生通知")
    void review_whenAlreadyReviewed_doesNotNotify() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThatThrownBy(() -> service.review(
                BOOKING_ID, new BookingReviewRequest("rejected", "x"), admin()))
                .isInstanceOf(BusinessException.class);
        verify(notificationService, never()).notifyBookingReviewed(any());
    }

    // ---------- 退回原因 ----------

    @Test
    @DisplayName("review：退回附原因 → 去頭尾空白後存入並回傳")
    void review_whenRejectedWithReason_storesStrippedReason() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        BookingResponse response = service.review(
                BOOKING_ID, new BookingReviewRequest("rejected", "　場地維修  "), admin());

        assertThat(response.rejectReason()).isEqualTo("場地維修");
        assertThat(pending.getRejectReason()).isEqualTo("場地維修");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "　　"})
    @DisplayName("review：退回但原因空白 → REJECT_REASON_REQUIRED 且狀態維持 pending")
    void review_whenRejectedWithoutReason_throwsReasonRequired(String reason) {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.review(
                BOOKING_ID, new BookingReviewRequest("rejected", reason), admin()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.REJECT_REASON_REQUIRED));
        assertThat(pending.getStatus()).isEqualTo(BookingStatus.PENDING);
    }

    @Test
    @DisplayName("review：核准時即使帶了原因也不儲存")
    void review_whenApprovedWithReason_ignoresReason() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        BookingResponse response = service.review(
                BOOKING_ID, new BookingReviewRequest("approved", "多帶的原因"), admin());

        assertThat(response.rejectReason()).isNull();
        assertThat(pending.getRejectReason()).isNull();
    }

    @Test
    @DisplayName("review：已 approved 再審核 → BOOKING_ALREADY_REVIEWED 且狀態不變")
    void review_whenApproved_throwsAlreadyReviewed() {
        Booking approved = booking(BookingStatus.APPROVED, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(approved));

        assertThatThrownBy(() -> service.review(
                BOOKING_ID, new BookingReviewRequest("rejected", "場地維修"), admin()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_ALREADY_REVIEWED));
        assertThat(approved.getStatus()).isEqualTo(BookingStatus.APPROVED);
    }

    @Test
    @DisplayName("review：已 rejected 再審核 → BOOKING_ALREADY_REVIEWED 且狀態不變")
    void review_whenRejected_throwsAlreadyReviewed() {
        Booking rejected = booking(BookingStatus.REJECTED, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(rejected));

        assertThatThrownBy(() -> service.review(
                BOOKING_ID, new BookingReviewRequest("approved", null), admin()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_ALREADY_REVIEWED));
        assertThat(rejected.getStatus()).isEqualTo(BookingStatus.REJECTED);
    }

    @Test
    @DisplayName("review：預約不存在 → BOOKING_NOT_FOUND")
    void review_whenNotFound_throwsNotFound() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.review(
                BOOKING_ID, new BookingReviewRequest("approved", null), admin()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
    }

    // ---------- 本人才能取消 ----------

    @Test
    @DisplayName("cancel：本人取消自己的 pending 預約 → 刪除成功")
    void cancel_whenOwnerAndPending_deletes() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        service.cancel(BOOKING_ID, user(OWNER_UID));

        verify(bookingRepository).delete(pending);
    }

    @Test
    @DisplayName("cancel：成功取消 → 發出 released 事件")
    void cancel_whenSuccess_publishesReleasedEvent() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OWNER_UID)));

        service.cancel(BOOKING_ID, user(OWNER_UID));

        verify(eventPublisher).publishEvent(new SlotChangedEvent(ROOM_ID, "2026-09-15", "morning", "released"));
    }

    @Test
    @DisplayName("cancel：非本人 → 不發事件")
    void cancel_whenNotOwner_doesNotPublishEvent() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OWNER_UID)));

        assertThatThrownBy(() -> service.cancel(BOOKING_ID, user(OTHER_UID)))
                .isInstanceOf(BusinessException.class);

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("cancel：非本人且非 admin → BOOKING_NOT_OWNER 且不刪除")
    void cancel_whenNotOwner_throwsBookingNotOwner() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, OWNER_UID)));

        assertThatThrownBy(() -> service.cancel(BOOKING_ID, user(OTHER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_OWNER));
        verify(bookingRepository, never()).delete(any(Booking.class));
    }

    @Test
    @DisplayName("cancel：預約沒有 userId（舊資料）時，一般使用者不能取消")
    void cancel_whenBookingHasNoUserId_throwsBookingNotOwner() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.PENDING, null)));

        assertThatThrownBy(() -> service.cancel(BOOKING_ID, user(OTHER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_OWNER));
    }

    @Test
    @DisplayName("cancel：admin 可取消別人的 pending 預約")
    void cancel_whenAdminAndNotOwner_deletes() {
        Booking pending = booking(BookingStatus.PENDING, OWNER_UID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(pending));

        service.cancel(BOOKING_ID, admin());

        verify(bookingRepository).delete(pending);
    }

    @Test
    @DisplayName("cancel：本人取消已 approved 的預約 → BOOKING_NOT_PENDING 且不刪除")
    void cancel_whenOwnerButApproved_throwsNotPending() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThatThrownBy(() -> service.cancel(BOOKING_ID, user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_PENDING));
        verify(bookingRepository, never()).delete(any(Booking.class));
    }

    @Test
    @DisplayName("cancel：預約不存在 → BOOKING_NOT_FOUND")
    void cancel_whenNotFound_throwsNotFound() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(BOOKING_ID, user(OWNER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
    }

    @Test
    @DisplayName("search：已評價的預約 reviewed=true，其餘 false，評價狀態一次查完")
    void search_marksReviewedBookings() {
        Booking reviewed = booking(BookingStatus.APPROVED, OWNER_UID);
        Booking notReviewed = booking(BookingStatus.APPROVED, OWNER_UID);
        notReviewed.setId(11L);
        when(bookingRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Sort.class))).thenReturn(List.of(reviewed, notReviewed));
        when(reviewRepository.findReviewedBookingIds(List.of(BOOKING_ID, 11L))).thenReturn(Set.of(BOOKING_ID));

        List<BookingResponse> result = service.search(user(OWNER_UID), null, null, null);

        assertThat(result).extracting(BookingResponse::id, BookingResponse::reviewed)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(BOOKING_ID, true),
                        org.assertj.core.groups.Tuple.tuple(11L, false));
    }

    @Test
    @DisplayName("search：沒有預約時不查評價")
    void search_empty_skipsReviewQuery() {
        when(bookingRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Sort.class))).thenReturn(List.of());

        assertThat(service.search(user(OWNER_UID), null, null, null)).isEmpty();
        verify(reviewRepository, never()).findReviewedBookingIds(any());
    }

    @Test
    @DisplayName("getById：帶出是否已評價")
    void getById_includesReviewed() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));
        when(reviewRepository.existsByBookingId(BOOKING_ID)).thenReturn(true);

        assertThat(service.getById(BOOKING_ID, user(OWNER_UID)).reviewed()).isTrue();
    }

    @Test
    @DisplayName("getById：非本人且非 admin → BOOKING_NOT_FOUND（A 查不到 B 的預約）")
    void getById_whenNotOwner_throwsNotFound() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThatThrownBy(() -> service.getById(BOOKING_ID, user(OTHER_UID)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.BOOKING_NOT_FOUND));
    }

    @Test
    @DisplayName("getById：admin 可查別人的預約")
    void getById_whenAdmin_returnsBooking() {
        when(bookingRepository.findById(BOOKING_ID))
                .thenReturn(Optional.of(booking(BookingStatus.APPROVED, OWNER_UID)));

        assertThat(service.getById(BOOKING_ID, admin()).id()).isEqualTo(BOOKING_ID);
    }

    @Test
    @DisplayName("search：一般使用者傳別人的 userId 會被換成自己的 uid（A 查不到 B 的預約）")
    void effectiveUserId_whenUser_ignoresRequestedUserId() {
        assertThat(BookingService.effectiveUserId(user(OTHER_UID), OWNER_UID)).isEqualTo(OTHER_UID);
        assertThat(BookingService.effectiveUserId(user(OTHER_UID), null)).isEqualTo(OTHER_UID);
    }

    @Test
    @DisplayName("search：admin 採用傳入的 userId，沒傳則不限")
    void effectiveUserId_whenAdmin_usesRequestedUserId() {
        assertThat(BookingService.effectiveUserId(admin(), OWNER_UID)).isEqualTo(OWNER_UID);
        assertThat(BookingService.effectiveUserId(admin(), null)).isNull();
    }
}
