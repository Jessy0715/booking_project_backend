package com.jessy.booking_project.review;

import com.jessy.booking_project.booking.Booking;
import com.jessy.booking_project.booking.BookingRepository;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.review.dto.ReviewCreateRequest;
import com.jessy.booking_project.review.dto.ReviewResponse;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** 評價。身分一律取自 token（AuthPrincipal），不收前端傳的 userId。 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    /** 場地評價列表的筆數上限，沒有分頁時防止一次撈全表。 */
    static final int MAX_LIST_SIZE = 100;

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final RoomService roomService;
    private final ReviewMapper reviewMapper;
    private final Clock clock;

    /**
     * 對自己的預約評價。檢查順序：存在 → 本人 → 已核准 → 日期已過 → 尚未評價。
     * 先查權限再查狀態，別人不該從錯誤訊息得知這筆預約的審核結果。
     */
    @Transactional
    public ReviewResponse create(Long bookingId, ReviewCreateRequest request, AuthPrincipal me) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        requireReviewable(booking, me);

        // 重複評價交給資料庫唯一約束判斷：先查再寫擋不住兩個同時進來的請求
        int inserted = reviewRepository.insertIfAbsent(
                booking.getId(), booking.getRoom().getId(), me.uid(), booking.getUserName(),
                request.rating(), orEmpty(request.comment()));
        if (inserted == 0) {
            throw new BusinessException(ErrorCode.REVIEW_ALREADY_EXISTS);
        }

        Review saved = reviewRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));
        return reviewMapper.toResponse(saved);
    }

    /** 某場地的評價，新的在前。場地不存在回 404。 */
    @Transactional(readOnly = true)
    public List<ReviewResponse> listByRoom(Long roomId) {
        roomService.requireRoom(roomId);
        return reviewRepository
                .findByRoom_IdOrderByCreatedAtDescIdDesc(roomId, PageRequest.of(0, MAX_LIST_SIZE))
                .stream()
                .map(reviewMapper::toResponse)
                .toList();
    }

    private void requireReviewable(Booking booking, AuthPrincipal me) {
        if (!Objects.equals(booking.getUserId(), me.uid())) {
            throw new BusinessException(ErrorCode.REVIEW_NOT_OWNER);
        }
        if (booking.getStatus() != BookingStatus.APPROVED) {
            throw new BusinessException(ErrorCode.REVIEW_BOOKING_NOT_APPROVED);
        }
        // 使用日當天還沒用完，隔天起才能評
        if (!booking.getBookingDate().isBefore(LocalDate.now(clock))) {
            throw new BusinessException(ErrorCode.REVIEW_TOO_EARLY);
        }
    }

    private String orEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
