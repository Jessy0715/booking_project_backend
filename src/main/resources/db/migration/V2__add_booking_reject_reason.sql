-- 3-1 的欄位變更：bookings.reject_reason（拒絕預約時的原因，可為空）。
-- 用 IF NOT EXISTS 是因為既有資料庫曾由 ddl-auto=update 建過這欄，兩種來源都要能遷移成功。
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS reject_reason varchar(500);
