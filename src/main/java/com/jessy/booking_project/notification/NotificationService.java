package com.jessy.booking_project.notification;

import com.jessy.booking_project.booking.Booking;
import com.jessy.booking_project.booking.BookingStatus;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.notification.dto.NotificationListResponse;
import com.jessy.booking_project.notification.dto.NotificationResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    /** 列表只回最近這麼多筆；未讀數另外用 count 算，不受此上限影響。 */
    static final int LIST_LIMIT = 50;

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;

    /**
     * 預約審核後建立通知。必須由審核的交易呼叫（沿用同一個交易），通知與狀態變更要一起成功或一起回滾。
     *
     * <p>舊版允許未登入預約（userId 為 null），沒有收件人就不建通知。
     */
    @Transactional
    public void notifyBookingReviewed(Booking booking) {
        if (booking.getUserId() == null) {
            return;
        }
        Notification n = new Notification();
        n.setUserId(booking.getUserId());
        n.setBooking(booking);
        if (booking.getStatus() == BookingStatus.APPROVED) {
            n.setType(NotificationType.BOOKING_APPROVED);
            n.setMessage("您預約的「%s」（%s）已核准".formatted(booking.getRoom().getTitle(), booking.getBookingDate()));
        } else {
            n.setType(NotificationType.BOOKING_REJECTED);
            n.setMessage(rejectedMessage(booking));
        }
        notificationRepository.save(n);
    }

    private String rejectedMessage(Booking booking) {
        String message = "您預約的「%s」（%s）已被拒絕，原因：%s"
                .formatted(booking.getRoom().getTitle(), booking.getBookingDate(), booking.getRejectReason());
        return message.length() > Notification.MESSAGE_MAX_LENGTH
                ? message.substring(0, Notification.MESSAGE_MAX_LENGTH)
                : message;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse listMine(AuthPrincipal me) {
        List<NotificationResponse> items = notificationRepository
                .findLatestByUserId(me.uid(), PageRequest.of(0, LIST_LIMIT)).stream()
                .map(notificationMapper::toResponse)
                .toList();
        return new NotificationListResponse(notificationRepository.countByUserIdAndReadFalse(me.uid()), items);
    }

    /** 不是自己的通知與不存在一律回 404，不洩漏別人通知是否存在。 */
    @Transactional
    public void markRead(Long id, AuthPrincipal me) {
        if (notificationRepository.markRead(id, me.uid()) == 0) {
            throw new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
        }
    }

    @Transactional
    public void markAllRead(AuthPrincipal me) {
        notificationRepository.markAllRead(me.uid());
    }
}
