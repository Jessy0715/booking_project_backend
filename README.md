# 攝影棚租借系統（後端）

攝影棚租借的預約平台：訪客瀏覽場地、會員預約時段、管理員審核與看營運數據。
本專案是把原本 Express + SQLite 的原型，用 Spring Boot + PostgreSQL 重寫的後端。
前端在另一個 repo：`booking_project_frontend`。

## 解決什麼問題

| 問題 | 做法 |
|---|---|
| 同一時段被重複預約 | PostgreSQL 部分唯一索引（同場地、同日期、同時段的有效預約只能有一筆），併發撞到回 409 |
| 別人剛訂走，畫面還顯示可預約 | 交易 commit 後用 SSE 推播時段變動 |
| 優惠碼在併發下超用 | 用條件式 `UPDATE` 扣使用次數 |
| 不知道該選哪間棚 | Claude API 依需求推薦場地；管理員可用它產生場地說明 |

其他功能：JWT 登入與角色權限、場地管理與圖片上傳、收藏、評價、站內通知、行事曆 `.ics` 匯出、營運統計。

## 架構

```mermaid
flowchart LR
    U[瀏覽器] --> FE["前端 booking_project_frontend<br/>React + TypeScript"]
    FE -- "REST / JSON（JWT）" --> BE["後端 Spring Boot<br/>:8088"]
    BE -- "SSE 時段變動" --> FE
    BE --> DB[(PostgreSQL)]
    BE --> IMG["圖片儲存<br/>本機磁碟或 Cloudinary"]
    BE --> AI[Claude API]
```

後端依功能分 package（`room`、`booking`、`auth`、`coupon` 等），主要分層為
Controller → Service → Repository；對外只回 DTO，不回 Entity。

回應格式統一：成功 `{"success":true,"data":{...}}`，失敗 `{"success":false,"message":"中文訊息"}`。

## 怎麼跑

需要：JDK 25、Docker、Node.js 與 npm（前端用）。

### 後端

```bash
cp .env.example .env        # 填入 ANTHROPIC_API_KEY
docker compose up -d        # PostgreSQL，主機埠 5433
./mvnw spring-boot:run      # http://localhost:8088（Windows 用 mvnw.cmd）
```

- API 文件：<http://localhost:8088/swagger-ui.html>
- `ANTHROPIC_API_KEY` 不可空白，否則啟動失敗。只想跑起來可填任意假值，AI 功能會無法使用
- 啟動時自動建立帳號：會員 `demo` / `demo1234`、管理員 `admin` / `admin1234`（admin 這組只是本機預設；正式環境必須設定環境變數 `ADMIN_PASSWORD`，啟動時 admin 密碼會改成這組）

### 前端

在前端 repo 目錄執行：

```bash
npm install
npm start                   # http://localhost:3000
```

後端網址預設 `http://localhost:8088`，可用 `REACT_APP_API_URL` 覆蓋。

### 測試

```bash
./mvnw test                 # 需要 PostgreSQL 在跑，且已設定 ANTHROPIC_API_KEY（假值即可）
```

GitHub Actions 在 push 到 `main`、`stage/**` 與對 `main` 開 PR 時執行同一組測試。

### 環境變數

本機除 `ANTHROPIC_API_KEY` 外都有預設值或可不填；部署時依需要覆蓋。

| 名稱 | 用途 |
|---|---|
| `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` | 資料庫連線 |
| `PORT` | 後端埠號 |
| `JWT_SECRET`、`JWT_EXPIRATION_SECONDS` | JWT 簽章與效期；部署時務必設定 `JWT_SECRET`（至少 32 bytes） |
| `CORS_ALLOWED_ORIGINS` | 允許的前端來源，逗號分隔 |
| `ANTHROPIC_API_KEY`、`ANTHROPIC_MODEL` | Claude API |
| `UPLOAD_STORAGE` | `local`（預設）或 `cloudinary` |
| `UPLOAD_DIR`、`UPLOAD_BASE_URL` | 本機儲存的資料夾與對外網址 |
| `CLOUDINARY_URL`、`CLOUDINARY_FOLDER` | Cloudinary 儲存 |
| `SPRING_PROFILES_ACTIVE` | 設 `demo` 啟用資料重置 |
| `DEMO_RESET_KEY`、`DEMO_RESET_CRON` | 重置端點密鑰與排程（預設每天 04:00 台北時間） |

### 灌入示範資料

新資料庫沒有場地。以 `demo` profile 啟動並設好 `DEMO_RESET_KEY`，再呼叫重置端點。
**重置會刪除預約、非管理員帳號與上傳圖片，場地還原成示範資料**，只用在展示環境。

```bash
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run
curl -X POST http://localhost:8088/api/demo/reset -H "X-Reset-Key: <你的 DEMO_RESET_KEY>"
```

## 技術選擇理由

| 選擇 | 理由與取捨 |
|---|---|
| Spring Boot 4.1 + Java 25 | 練習分層架構與 DTO 邊界。代價是網路上多數教學仍是 3.x |
| PostgreSQL | 部分唯一索引可以只限制「有效」預約，取消或退回的時段能再被訂 |
| Flyway | 上述索引 Hibernate 做不出來，需要版本化的 SQL。目前 `ddl-auto` 仍是 `update`，尚未完全交給 Flyway |
| SSE 而非 WebSocket | 只需伺服器單向通知，瀏覽器 `EventSource` 會自動重連 |
| 訂閱與限流存在記憶體 | 不必多架 Redis；代價是只適用單一實例 |
| JWT | 前後端分離，用 token 帶身分與角色 |
| 圖片儲存抽成介面 | 本機開發不需雲端帳號；部署到容器時改用 Cloudinary |
| 只對 AI 推薦限流 | 這是一般會員可呼叫、且每次都花錢的端點（每人每分鐘 3 次） |
| Docker 多階段建置 | 執行映像只含 JRE，並以非 root 使用者執行 |
