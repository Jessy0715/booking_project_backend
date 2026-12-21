package com.jessy.booking_project.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 固定時間窗的記憶體內計數器：同一個 key 在一個時間窗內最多 limit 次。
 *
 * <p>選固定窗而非滑動窗：實作簡單、每個 key 只佔一筆資料；代價是窗邊界可能瞬間放行兩倍，
 * 對「擋刷」的目的可以接受。只適用單一實例部署，多實例要改走 Redis。
 */
final class FixedWindowRateLimiter {

    /** key 數量超過這個值才順手清掉過期的，避免攻擊者用大量不同 key 撐爆記憶體。 */
    private static final int PURGE_THRESHOLD = 10_000;

    private record Window(long startMillis, int count) {
    }

    private final Clock clock;
    private final long windowMillis;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    FixedWindowRateLimiter(Clock clock, Duration window) {
        this.clock = clock;
        this.windowMillis = window.toMillis();
    }

    /** 嘗試取得一次額度；超過上限回 false（不累計）。 */
    boolean tryAcquire(String key, int limit) {
        long now = clock.millis();
        if (windows.size() > PURGE_THRESHOLD) {
            windows.values().removeIf(w -> isExpired(w, now));
        }
        boolean[] allowed = {false};
        windows.compute(key, (k, w) -> {
            Window current = (w == null || isExpired(w, now)) ? new Window(now, 0) : w;
            if (current.count() >= limit) {
                return current;
            }
            allowed[0] = true;
            return new Window(current.startMillis(), current.count() + 1);
        });
        return allowed[0];
    }

    /** 這個 key 的時間窗還剩幾秒（至少 1），給 Retry-After 用。 */
    long retryAfterSeconds(String key) {
        Window w = windows.get(key);
        if (w == null) {
            return 1;
        }
        long remainMillis = w.startMillis() + windowMillis - clock.millis();
        return Math.max(1, (remainMillis + 999) / 1000);
    }

    private boolean isExpired(Window w, long now) {
        return now - w.startMillis() >= windowMillis;
    }
}
