package com.jessy.booking_project.common;

import org.springframework.http.HttpStatus;

/**
 * 全站錯誤碼。狀態碼與中文訊息集中在這裡 —— 契約要求「訊息照抄舊版」，一張表最好對照。
 *
 * <p>加新錯誤只要加一行，不用開新 class、不用加 handler。
 */
public enum ErrorCode {

    // 404
    ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "場地不存在"),
    BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND, "預約不存在"),
    NOTIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "通知不存在"),
    ROUTE_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到此路由"),

    // 400
    BOOKING_ALREADY_REVIEWED(HttpStatus.BAD_REQUEST, "此預約已審核完畢，無法再次變更"),
    BOOKING_NOT_PENDING(HttpStatus.BAD_REQUEST, "只能取消審核中 (pending) 的預約"),
    REJECT_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "拒絕預約時必須填寫拒絕原因"),
    BOOKING_CALENDAR_NOT_APPROVED(HttpStatus.BAD_REQUEST, "預約審核通過後才能加入行事曆"),
    REVIEW_BOOKING_NOT_APPROVED(HttpStatus.BAD_REQUEST, "預約審核通過後才能評價"),
    REVIEW_TOO_EARLY(HttpStatus.BAD_REQUEST, "預約日期過後才能評價"),
    COUPON_NOT_FOUND(HttpStatus.BAD_REQUEST, "優惠碼不存在"),
    COUPON_EXPIRED(HttpStatus.BAD_REQUEST, "優惠碼已過期"),
    COUPON_VALUE_INVALID(HttpStatus.BAD_REQUEST, "百分比折扣必須介於 1 到 100"),
    COUPON_EXPIRES_INVALID(HttpStatus.BAD_REQUEST, "到期時間格式錯誤，或已早於現在"),
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "起始日期不能晚於結束日期"),
    INVALID_MIN_CAPACITY(HttpStatus.BAD_REQUEST, "容納人數 minCapacity 必須為正整數"),
    MIN_CAPACITY_TOO_LARGE(HttpStatus.BAD_REQUEST, "容納人數 minCapacity 不能超過 1000"),
    KEYWORD_TOO_LONG(HttpStatus.BAD_REQUEST, "關鍵字 keyword 不能超過 50 個字"),
    FACILITY_TOO_LONG(HttpStatus.BAD_REQUEST, "設備 facility 不能超過 50 個字"),
    UNREADABLE_BODY(HttpStatus.BAD_REQUEST, "請求內容格式錯誤"),
    UPLOAD_EMPTY(HttpStatus.BAD_REQUEST, "請選擇要上傳的圖片"),
    UPLOAD_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "只支援 jpg / png / webp 格式的圖片"),

    // 413 / 415
    UPLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "圖片大小不能超過 5 MB"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "請求格式不支援，上傳檔案請用 multipart/form-data"),

    // 401 / 403
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "帳號或密碼錯誤"),
    BOOKING_NOT_OWNER(HttpStatus.FORBIDDEN, "不能取消別人的預約"),
    BOOKING_CALENDAR_NOT_OWNER(HttpStatus.FORBIDDEN, "不能下載別人的預約"),
    REVIEW_NOT_OWNER(HttpStatus.FORBIDDEN, "不能評價別人的預約"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "權限不足"),

    // 409
    DUPLICATE_ACCOUNT(HttpStatus.CONFLICT, "此帳號已被使用"),
    BOOKING_SLOT_APPROVED(HttpStatus.CONFLICT, "該時段已核准，無法重複預約"),
    BOOKING_SLOT_PENDING(HttpStatus.CONFLICT, "該時段已有人申請中，請選擇其他時間"),
    REVIEW_ALREADY_EXISTS(HttpStatus.CONFLICT, "此預約已評價過"),
    COUPON_CODE_DUPLICATE(HttpStatus.CONFLICT, "此優惠碼已存在"),
    COUPON_EXHAUSTED(HttpStatus.CONFLICT, "優惠碼使用次數已達上限"),

    // 429
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "請求太頻繁，請稍後再試"),

    // 500
    UPLOAD_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "圖片儲存失敗"),
    IMAGE_NOT_READABLE(HttpStatus.INTERNAL_SERVER_ERROR, "讀取圖片失敗"),
    AI_GENERATION_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "AI 生成失敗，請稍後再試"),
    AI_RECOMMEND_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "AI 推薦暫時無法使用，請稍後再試，或直接瀏覽場地列表"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "伺服器內部錯誤");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
