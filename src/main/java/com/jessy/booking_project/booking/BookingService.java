package com.jessy.booking_project.booking;

import com.jessy.booking_project.auth.User;
import com.jessy.booking_project.booking.dto.BookingCalendarFile;
import com.jessy.booking_project.booking.dto.BookingCreateRequest;
import com.jessy.booking_project.booking.dto.BookingResponse;
import com.jessy.booking_project.booking.dto.BookingReviewRequest;
import com.jessy.booking_project.booking.dto.SlotAvailabilityResponse;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.coupon.CouponRedemption;
import com.jessy.booking_project.coupon.CouponService;
import com.jessy.booking_project.notification.NotificationService;
import com.jessy.booking_project.review.ReviewRepository;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    /** 「佔用時段」的狀態。rejected 不算，被退回後別人還能約。 */
    private static final List<BookingStatus> ACTIVE_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.APPROVED);

    private final BookingRepository bookingRepository;
    private final RoomService roomService;
    private final BookingMapper bookingMapper;
    private final BookingCalendarMapper calendarMapper;
    private final NotificationService notificationService;
    private final CouponService couponService;
    private final ApplicationEventPublisher eventPublisher;
    private final ReviewRepository reviewRepository;

    /**
     * 契約：三個條件可選、AND 組合、created_at 由新到舊、不分頁。
     *
     * <p>防 IDOR：一般使用者傳入的 userId 一律忽略，強制換成自己的 uid；
     * 只有 admin 才能用 userId／roomId 查別人。
     */
    @Transactional(readOnly = true)
    public List<BookingResponse> search(AuthPrincipal me, Long userId, BookingStatus status, Long roomId) {
        List<Booking> bookings = bookingRepository.findAll(
                BookingSpecifications.filter(effectiveUserId(me, userId), status, roomId),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        // Mapper 裡的 getRoom() 必須在這個 @Transactional 內執行，
        // 離開交易後 LAZY 關聯就撈不到了（open-in-view 已關）。
        if (bookings.isEmpty()) {
            return List.of();
        }
        Set<Long> reviewedIds = reviewRepository.findReviewedBookingIds(
                bookings.stream().map(Booking::getId).toList());
        return bookings.stream()
                .map(b -> bookingMapper.toResponse(b, reviewedIds.contains(b.getId())))
                .toList();
    }

    /** 非 admin 一律鎖定自己的 uid；admin 才採用傳入的條件（可為 null＝不限）。 */
    static Long effectiveUserId(AuthPrincipal me, Long requestedUserId) {
        return User.ROLE_ADMIN.equals(me.role()) ? requestedUserId : me.uid();
    }

    /**
     * 非本人且非 admin 一律回 BOOKING_NOT_FOUND（404），
     * 不用 403，避免讓人從狀態碼得知別人的預約 id 是否存在。
     */
    @Transactional(readOnly = true)
    public BookingResponse getById(Long id, AuthPrincipal me) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!User.ROLE_ADMIN.equals(me.role()) && !Objects.equals(booking.getUserId(), me.uid())) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return bookingMapper.toResponse(booking, reviewRepository.existsByBookingId(booking.getId()));
    }

    /**
     * 產生單筆預約的行事曆檔。只有本人或 admin 能下載（防 IDOR）。
     *
     * <p>先查權限再查狀態：別人不該從錯誤訊息得知這筆預約的審核結果。
     */
    @Transactional(readOnly = true)
    public BookingCalendarFile getCalendarFile(Long id, AuthPrincipal me) {
        Booking booking = bookingRepository.findWithRoomById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        if (!User.ROLE_ADMIN.equals(me.role()) && !Objects.equals(booking.getUserId(), me.uid())) {
            throw new BusinessException(ErrorCode.BOOKING_CALENDAR_NOT_OWNER);
        }
        if (!BookingCalendarMapper.canAddToCalendar(booking)) {
            throw new BusinessException(ErrorCode.BOOKING_CALENDAR_NOT_APPROVED);
        }
        return calendarMapper.toCalendarFile(booking);
    }

    /**
     * 某棚某天三個時段各自的狀態。
     *
     * <p>這個回應沒有對應的 Entity，所以不走 Mapper —— 它是「算」出來的，不是「轉」出來的。
     */
    @Transactional(readOnly = true)
    public SlotAvailabilityResponse getSlotAvailability(Long roomId, LocalDate date) {
        roomService.requireRoom(roomId);   // 不存在會丟 404

        // 一次查完這天所有有效預約，再依時段分組。舊版是三個時段各查一次。
        // 唯一索引保證同一時段最多一筆有效預約，所以 key 不會重複；merge 只是保險。
        Map<TimeSlot, BookingStatus> taken = bookingRepository
                .findByRoom_IdAndBookingDateAndStatusIn(roomId, date, ACTIVE_STATUSES)
                .stream()
                .collect(Collectors.toMap(Booking::getTimeSlot, Booking::getStatus, (a, b) -> a));

        return new SlotAvailabilityResponse(
                statusOf(taken, TimeSlot.MORNING),
                statusOf(taken, TimeSlot.AFTERNOON),
                statusOf(taken, TimeSlot.NIGHT));
    }

    /** 該時段有預約 → 回它的狀態（pending / approved）；沒有 → available。 */
    private String statusOf(Map<TimeSlot, BookingStatus> taken, TimeSlot slot) {
        BookingStatus status = taken.get(slot);
        return status == null ? SlotAvailabilityResponse.AVAILABLE : status.value();
    }

    /*
    *   帶 roomId 去問 room 模組「這間棚在不在」→ 拿回 Room
        把前端傳的字串 timeSlot（如 "morning"）轉成 Java enum
        帶 roomId + 日期 + 時段 去 booking 表查「這個時段有沒有人已經佔了」
        查到 → 依對方是 approved 還是 pending，丟出對應的中文錯誤，流程中止
        沒查到 → 繼續下一步
        把 Room、使用者 id（從 token 拿，不採信前端傳的）組成一筆新的 Booking，存進資料庫
        把存好的資料轉成回應格式，回給前端
    *
    *
    * 如果 booking 直接注入 RoomRepository，假設之後 Room 加了 deleted 欄位，被刪的棚不能再被預約。如果 booking 直接用 RoomRepository，要修就得在 BookingService 補 if (room.isDeleted()) throw ...。而 SlotService、RoomController……每個用到 roomRepository 的地方都要各補一次，漏一個就是漏洞。
    * 原則上自己的地盤用自己的 repo
    * */
    @Transactional
    public BookingResponse create(BookingCreateRequest request, AuthPrincipal me) {
        Room room = roomService.requireRoom(request.roomId()); //這裡是跨模組改走service 的用法 (在 booking 使用room)
        TimeSlot slot = TimeSlot.fromValue(request.timeSlot());

        // 衝突檢查：同棚 + 同天 + 同時段，只要有 pending 或 approved 就不能再訂
        bookingRepository.findFirstByRoom_IdAndBookingDateAndTimeSlotAndStatusIn(
                        room.getId(), request.date(), slot, ACTIVE_STATUSES)
                .ifPresent(existing -> {
                    // 依對方的狀態回不同訊息（契約規定兩句不同的中文）
                    ErrorCode code = existing.getStatus() == BookingStatus.APPROVED
                            ? ErrorCode.BOOKING_SLOT_APPROVED
                            : ErrorCode.BOOKING_SLOT_PENDING;
                    throw new BusinessException(code);
                });

        Booking newBooking = bookingMapper.toEntity(request, room, me.uid());
        applyCoupon(newBooking, request.couponCode(), room, slot);
        Booking saved = bookingRepository.save(newBooking);
        eventPublisher.publishEvent(SlotChangedEvent.booked(saved));

        // 業務里程碑：之後查「這個時段到底是誰約走的」靠這一行
        log.info("預約建立：id={}, roomId={}, date={}, slot={}, uid={}",
                saved.getId(), room.getId(), request.date(), slot, me.uid());

        return bookingMapper.toResponse(saved);
    }

    /**
     * 有帶優惠碼才折抵。放在時段衝突檢查之後：時段被占走時不必白白驗證優惠碼；
     * 額度扣除與預約寫入在同一個交易，後者失敗前者一起回滾。
     */
    private void applyCoupon(Booking booking, String couponCode, Room room, TimeSlot slot) {
        if (couponCode == null || couponCode.isBlank()) {
            return;
        }
        int originalPrice = priceOf(room, slot);
        CouponRedemption redemption = couponService.redeem(couponCode, originalPrice);
        booking.setCouponCode(redemption.code());
        booking.setOriginalPrice(originalPrice);
        booking.setDiscountAmount(redemption.discountAmount());
    }

    private int priceOf(Room room, TimeSlot slot) {
        return switch (slot) {
            case MORNING -> room.getPriceMorning();
            case AFTERNOON -> room.getPriceAfternoon();
            case NIGHT -> room.getPriceNight();
        };
    }

    /**
     * 審核。Controller 已限 admin，這裡只管狀態機。
     *
     * <p>me 不參與任何判斷，只用來寫稽核 log —— 「這筆是誰審的」是事後查得到的唯一來源。
     */
    @Transactional
    public BookingResponse review(Long id, BookingReviewRequest request, AuthPrincipal me) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        // 狀態機：只有 PENDING 能被審核，approved / rejected 都是終點，不能再改
        // booking.getStatus() 輸出的值是 'BookingStatus.xxxx' ，非xxxx
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_REVIEWED);
        }

        BookingStatus from = booking.getStatus();
        BookingStatus to = BookingStatus.fromValue(request.status());
        // 先算原因再改狀態：缺原因時 Entity 要維持原樣
        String rejectReason = rejectReasonFor(to, request.rejectReason());
        booking.setStatus(to);
        booking.setRejectReason(rejectReason);
        // 同一個交易內建通知：狀態變更與通知一起成功或一起回滾
        notificationService.notifyBookingReviewed(booking);
        if (to == BookingStatus.REJECTED) {
            eventPublisher.publishEvent(SlotChangedEvent.released(booking));
        }

        // 狀態轉換 + 誰做的 = 稽核紀錄。「這筆為什麼被退回、誰退的」要能回答
        log.info("預約審核：id={}, {} → {}, admin={}(uid={})",
                booking.getId(), from, booking.getStatus(), me.account(), me.uid());

        return bookingMapper.toResponse(booking);
    }

    /** 退回必須附原因（去頭尾空白）；其他結果一律不存原因，避免已核准的預約帶著拒絕理由。 */
    private String rejectReasonFor(BookingStatus result, String input) {
        if (result != BookingStatus.REJECTED) {
            return null;
        }
        // 用 isBlank / strip 而不是 trim：全形空白也要擋掉
        if (input == null || input.isBlank()) {
            throw new BusinessException(ErrorCode.REJECT_REASON_REQUIRED);
        }
        return input.strip();
    }

    /** 取消。本人或 admin 才能取消，且只能取消 pending 的。 */
    @Transactional
    public void cancel(Long id, AuthPrincipal me) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        // 本人檢查（防 IDOR）：admin 可以取消任何人的；一般 user 只能取消自己的
        boolean isAdmin = User.ROLE_ADMIN.equals(me.role());
        // 訂的人 == 登入的人嗎？
        // Objects.equals 能安全處理 userId 是 null 的舊資料，不會 NPE (NullPointerException)
        boolean isOwner = Objects.equals(booking.getUserId(), me.uid());

        if (!isAdmin && !isOwner) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_OWNER);
        }

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PENDING);
        }
        bookingRepository.delete(booking);
        eventPublisher.publishEvent(SlotChangedEvent.released(booking));

        // 記 isAdmin：admin 代為取消別人的預約是敏感操作，要能查
        log.info("預約取消：id={}, 操作者uid={}, isAdmin={}", booking.getId(), me.uid(), isAdmin);
    }

    /** 統計用：全期間有效預約（佔用時段的那些）的分組筆數。 */
    @Transactional(readOnly = true)
    public List<BookingCountRow> countActiveBookings() {
        return bookingRepository.countGrouped(ACTIVE_STATUSES);
    }

    /** 統計用：使用日期落在 [from, to]（含頭尾）的有效預約分組筆數。 */
    @Transactional(readOnly = true)
    public List<BookingCountRow> countActiveBookingsBetween(LocalDate from, LocalDate to) {
        return bookingRepository.countGroupedByBookingDateBetween(ACTIVE_STATUSES, from, to);
    }

    /** 清空所有預約（含已軟刪除的）。只給 Demo 站每日重置用。 */
    @Transactional
    public int deleteAllForDemoReset() {
        return bookingRepository.hardDeleteAll();
    }
}
