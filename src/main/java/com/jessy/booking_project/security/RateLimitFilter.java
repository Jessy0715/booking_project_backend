package com.jessy.booking_project.security;

import com.jessy.booking_project.common.ErrorCode;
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

/**
 * AI 功能的頻率限制（記憶體內，單一實例）：AI 推薦、AI 產生場地文案各自每位使用者每分鐘最多 3 次，
 * 避免 Claude API 費用被刷爆（admin 是公開的展示帳號，文案產生也要擋）。
 *
 * <p>場地搜尋、登入註冊、SSE 連線的限流已移除（2026-12-22，等有需求再加）。
 * 依「使用者」而不是 IP 計算，所以部署在反向代理後面也不受影響。
 *
 * <p>必須排在 {@link JwtAuthenticationFilter} 之後：要先知道身分才能依使用者計數。
 * 刻意不註冊成 Bean —— Filter Bean 會被 Spring Boot 另外掛進 servlet 容器，
 * 那一次執行時還沒有身分，OncePerRequestFilter 會讓後面真正的那次被跳過。
 */
public class RateLimitFilter extends OncePerRequestFilter {

    static final Duration WINDOW = Duration.ofMinutes(1);
    static final int AI_PER_USER = 3;

    private static final String AI_RECOMMEND = "/api/ai/room-recommendations";
    private static final String AI_DESCRIPTION = "/api/ai/room-description";

    private final FixedWindowRateLimiter limiter;

    public RateLimitFilter(Clock clock) {
        this.limiter = new FixedWindowRateLimiter(clock, WINDOW);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String key = aiKey(request);
        if (key != null && !limiter.tryAcquire(key, AI_PER_USER)) {
            reject(response, limiter.retryAfterSeconds(key));
            return;
        }
        chain.doFilter(request, response);
    }

    /** AI 端點且已登入才計數，兩個端點各自一份額度；沒登入的請求放行，交給後面的授權規則回 401／403。 */
    private String aiKey(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return null;
        }
        String bucket = switch (request.getRequestURI()) {
            case AI_RECOMMEND -> "ai:";
            case AI_DESCRIPTION -> "ai-description:";
            default -> null;
        };
        Long uid = currentUserId();
        return bucket == null || uid == null ? null : bucket + uid;
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.uid();
        }
        return null;
    }

    private void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        JsonErrorWriter.write(response, ErrorCode.TOO_MANY_REQUESTS.status(), ErrorCode.TOO_MANY_REQUESTS.message());
    }
}
