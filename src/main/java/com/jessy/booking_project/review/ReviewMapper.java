package com.jessy.booking_project.review;

import com.jessy.booking_project.review.dto.ReviewResponse;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Entity → Response DTO。時間格式與 RoomMapper 一致。 */
@Component
public class ReviewMapper {

    private static final DateTimeFormatter CREATED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    public ReviewResponse toResponse(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getBookingId(),
                // room 是 LAZY proxy，只取 id 不會觸發查詢
                review.getRoom().getId(),
                review.getUserName(),
                review.getRating(),
                review.getContent(),
                CREATED_AT_FORMAT.format(review.getCreatedAt())
        );
    }
}
