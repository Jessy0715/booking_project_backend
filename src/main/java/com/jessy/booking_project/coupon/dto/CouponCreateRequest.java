package com.jessy.booking_project.coupon.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/** 後台建立優惠碼。契約 §5.25。 */
@Schema(name = "CouponCreateRequest", description = "建立優惠碼。代碼不分大小寫，一律以大寫儲存。")
public record CouponCreateRequest(

        @NotBlank(message = "優惠碼為必填")
        @Pattern(regexp = "[A-Za-z0-9_-]{3,32}", message = "優惠碼需為 3–32 個英數字、底線或連字號")
        @Schema(description = "優惠碼", example = "SPRING20",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String code,

        @NotBlank(message = "折扣方式為必填")
        @Pattern(regexp = "percent|fixed", message = "type 必須是 percent / fixed")
        @Schema(description = "折扣方式：percent = 折抵百分比，fixed = 折抵固定金額",
                example = "percent", allowableValues = {"percent", "fixed"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String type,

        @NotNull(message = "折扣數值為必填")
        @Positive(message = "折扣數值必須為正整數")
        @Schema(description = "percent 時為 1–100；fixed 時為折抵金額（元）", example = "20",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer value,

        @NotNull(message = "使用次數上限為必填")
        @Positive(message = "使用次數上限必須為正整數")
        @Schema(description = "全站可被使用的總次數", example = "100",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer maxUses,

        @NotBlank(message = "到期時間為必填")
        @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}",
                message = "到期時間格式需為 yyyy-MM-dd HH:mm:ss")
        @Schema(description = "到期時間（UTC），格式 `yyyy-MM-dd HH:mm:ss`，必須晚於現在",
                example = "2026-12-31 15:59:59",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String expiresAt
) {
}
