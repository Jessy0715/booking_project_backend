package com.jessy.booking_project.booking.dto;

import com.jessy.booking_project.booking.Booking;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 審核。契約 §5.10：status 只接受 approved / rejected，rejected 必須附原因。 */
@Schema(
        name = "BookingReviewRequest",
        description = "admin 審核的結果。只有 `pending` 的預約能被審核，已審核過的回 400。")
public record BookingReviewRequest(

        @NotBlank(message = "status 只能是 approved 或 rejected")
        @Pattern(regexp = "approved|rejected", message = "status 只能是 approved 或 rejected")
        @Schema(description = "審核結果。`approved` 繼續佔用時段，`rejected` 釋出時段。"
                + "送 `pending` 或其他值回 400。",
                example = "approved",
                allowableValues = {"approved", "rejected"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String status,

        // 「退回時必填」要看另一個欄位，由 BookingService 檢查；這裡只管長度
        @Size(max = Booking.REJECT_REASON_MAX_LENGTH, message = "拒絕原因不可超過 500 字")
        @Schema(description = "拒絕原因。`status` 為 `rejected` 時必填（不可只有空白），"
                + "`approved` 時忽略。",
                example = "該時段場地維修",
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String rejectReason
) {
}
