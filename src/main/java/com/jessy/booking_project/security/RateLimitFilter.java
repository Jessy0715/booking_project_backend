package com.jessy.booking_project.security;

import com.jessy.booking_project.common.ErrorCode;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 公開與高成本端點的頻率限制（記憶體內，單一實例）。
 *
 * <p>必須排在 {@link JwtAuthenticationFilter} 之後：AI 推薦要依「使用者」限流，得先知道身分。
 * 刻意不註冊成 Bean —— Filter Bean 會被 Spring Boot 另外掛進 servlet 容器，
 * 那一次執行時還沒有身分，OncePerRequestFilter 會讓後面真正的那次被跳過。
 *
 * <p>IP 取 {@code getRemoteAddr()}，這裡不自己讀 X-Forwarded-For（可偽造）。
 * 部署在反向代理後面時，由 Tomcat 依 {@code server.forward-headers-strategy=native}
 * 只對內網代理採信該標頭並還原真實 IP（見 application.properties 與 ForwardedClientIpTest）。
 */
public class RateLimitFilter extends OncePerRequestFilter {

    static final Duration WINDOW = Duration.ofMinutes(1);
    static final int SEARCH_PER_IP = 60;
    static final int AUTH_PER_IP = 10;
    static final int AI_PER_USER = 3;
    static final int SSE_CONNECTIONS_PER_IP = 5;

    private static final String ROOMS_LIST = "/api/rooms";
    private static final String LOGIN = "/api/auth/login";
    private static final String REGISTER = "/api/auth/register";
    private static final String AI_RECOMMEND = "/api/ai/room-recommendations";
    private static final String SLOT_STREAM_SUFFIX = "/slots/stream";
    private static final String ROOMS_PREFIX = "/api/rooms/";

    private final FixedWindowRateLimiter limiter;
    private final Map<String, Integer> sseConnections = new ConcurrentHashMap<>();

    public RateLimitFilter(Clock clock) {
        this.limiter = new FixedWindowRateLimiter(clock, WINDOW);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String method = request.getMethod();
        String path = request.getRequestURI();
        String ip = request.getRemoteAddr();

        if (isSlotStream(method, path)) {
            filterSlotStream(request, response, chain, ip);
            return;
        }

        if (!withinWindowLimit(method, path, ip)) {
            reject(response, retryAfter(method, path, ip));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean withinWindowLimit(String method, String path, String ip) {
        String key = windowKey(method, path, ip);
        if (key == null) {
            return true;
        }
        return limiter.tryAcquire(key, limitOf(path));
    }

    private long retryAfter(String method, String path, String ip) {
        return limiter.retryAfterSeconds(windowKey(method, path, ip));
    }

    /** 這個請求該被算進哪個桶子；不在限流範圍回 null。 */
    private String windowKey(String method, String path, String ip) {
        if ("GET".equals(method) && ROOMS_LIST.equals(path)) {
            return "search:" + ip;
        }
        if ("POST".equals(method) && (LOGIN.equals(path) || REGISTER.equals(path))) {
            return "auth:" + path + ":" + ip;
        }
        if ("POST".equals(method) && AI_RECOMMEND.equals(path)) {
            Long uid = currentUserId();
            // 沒登入的請求不在這裡處理，交給後面的授權規則回 401
            return uid == null ? null : "ai:" + uid;
        }
        return null;
    }

    private int limitOf(String path) {
        if (AI_RECOMMEND.equals(path)) {
            return AI_PER_USER;
        }
        if (LOGIN.equals(path) || REGISTER.equals(path)) {
            return AUTH_PER_IP;
        }
        return SEARCH_PER_IP;
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.uid();
        }
        return null;
    }

    private boolean isSlotStream(String method, String path) {
        return "GET".equals(method) && path.startsWith(ROOMS_PREFIX) && path.endsWith(SLOT_STREAM_SUFFIX);
    }

    /** SSE 是長連線，限的是「同時連線數」；連線結束（含逾時、斷線）時歸還名額。 */
    private void filterSlotStream(HttpServletRequest request, HttpServletResponse response,
                                  FilterChain chain, String ip) throws ServletException, IOException {
        if (!acquireConnection(ip)) {
            reject(response, 1);
            return;
        }
        boolean handedOver = false;
        try {
            chain.doFilter(request, response);
            handedOver = handOverToAsyncListener(request, ip);
        } finally {
            if (!handedOver) {
                releaseConnection(ip);
            }
        }
    }

    /** 串流已進入非同步就改由連線結束事件歸還名額；同步結束（如 404）則回 false 由呼叫端歸還。 */
    private boolean handOverToAsyncListener(HttpServletRequest request, String ip) {
        if (!request.isAsyncStarted()) {
            return false;
        }
        try {
            request.getAsyncContext().addListener(releaseOnFinish(ip));
            return true;
        } catch (IllegalStateException e) {
            // 登記監聽前連線已結束，名額由呼叫端歸還
            logger.debug("SSE 連線在登記監聽前已結束");
            return false;
        }
    }

    private boolean acquireConnection(String ip) {
        boolean[] acquired = {false};
        sseConnections.compute(ip, (k, n) -> {
            int current = n == null ? 0 : n;
            if (current >= SSE_CONNECTIONS_PER_IP) {
                return current;
            }
            acquired[0] = true;
            return current + 1;
        });
        return acquired[0];
    }

    void releaseConnection(String ip) {
        sseConnections.computeIfPresent(ip, (k, n) -> n <= 1 ? null : n - 1);
    }

    private AsyncListener releaseOnFinish(String ip) {
        return new AsyncListener() {
            @Override
            public void onComplete(AsyncEvent event) {
                releaseConnection(ip);
            }

            @Override
            public void onTimeout(AsyncEvent event) {
                // 逾時之後容器一定會接著呼叫 onComplete，名額在那裡歸還
            }

            @Override
            public void onError(AsyncEvent event) {
                // 同上，onComplete 會接著觸發
            }

            @Override
            public void onStartAsync(AsyncEvent event) {
                // 重新進入非同步：同一條連線，不重複計數
            }
        };
    }

    private void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        JsonErrorWriter.write(response, ErrorCode.TOO_MANY_REQUESTS.status(), ErrorCode.TOO_MANY_REQUESTS.message());
    }
}
