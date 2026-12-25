# 攝影棚租借系統（後端）

攝影棚租借的預約平台：訪客瀏覽場地、會員預約時段、管理員審核與看營運數據。
本專案是把原本 Express + SQLite 的原型，用 Spring Boot + PostgreSQL 重寫的後端。

## 怎麼跑

需要：JDK 25、Docker。

```bash
cp .env.example .env        # 填入 ANTHROPIC_API_KEY
docker compose up -d        # PostgreSQL，主機埠 5433
./mvnw spring-boot:run      # http://localhost:8088（Windows 用 mvnw.cmd）
./mvnw test                 # 測試，需要 PostgreSQL 在跑
```

- API 文件：<http://localhost:8088/swagger-ui.html>
- `ANTHROPIC_API_KEY` 不可空白，否則啟動失敗。只想跑起來可填任意假值，AI 功能會無法使用
