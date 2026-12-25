package com.jessy.booking_project.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private static final String LIMIT_MESSAGE = "請求太頻繁，請稍後再試";

    /** 可手動撥快的時鐘，測時間窗重置。 */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private MutableClock clock;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        filter = new RateLimitFilter(clock);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse call(String method, String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private void loginAs(long uid) {
        AuthPrincipal principal = new AuthPrincipal(uid, "user" + uid, "user");
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    @DisplayName("AI 推薦：同一使用者第 4 次 → 429")
    void aiRecommend_overLimitPerUser_returns429() throws Exception {
        loginAs(7L);
        for (int i = 0; i < RateLimitFilter.AI_PER_USER; i++) {
            assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(200);
        }

        assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("AI 推薦：依使用者而非 IP，換一個使用者不受影響")
    void aiRecommend_otherUser_isIndependent() throws Exception {
        loginAs(7L);
        for (int i = 0; i <= RateLimitFilter.AI_PER_USER; i++) {
            call("POST", "/api/ai/room-recommendations", "1.1.1.1");
        }

        loginAs(8L);

        assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("AI 推薦：未登入不計數，放行讓授權規則回 401")
    void aiRecommend_anonymous_passesThrough() throws Exception {
        for (int i = 0; i < RateLimitFilter.AI_PER_USER + 2; i++) {
            assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }


    @Test
    @DisplayName("AI 推薦：超過上限 → 429、中文訊息、帶 Retry-After")
    void aiRecommend_overLimit_hasMessageAndRetryAfter() throws Exception {
        loginAs(7L);
        for (int i = 0; i < RateLimitFilter.AI_PER_USER; i++) {
            call("POST", "/api/ai/room-recommendations", "1.1.1.1");
        }

        MockHttpServletResponse response = call("POST", "/api/ai/room-recommendations", "1.1.1.1");

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains(LIMIT_MESSAGE);
        assertThat(response.getHeader("Retry-After")).isNotNull();
    }

    @Test
    @DisplayName("AI 推薦：時間窗過後額度重置")
    void aiRecommend_afterWindow_resets() throws Exception {
        loginAs(7L);
        for (int i = 0; i <= RateLimitFilter.AI_PER_USER; i++) {
            call("POST", "/api/ai/room-recommendations", "1.1.1.1");
        }

        clock.advance(RateLimitFilter.WINDOW);

        assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("其他端點（搜尋、登入、SSE）不再限流")
    void otherEndpoints_areNotLimited() throws Exception {
        for (int i = 0; i < 100; i++) {
            assertThat(call("GET", "/api/rooms", "1.1.1.1").getStatus()).isEqualTo(200);
            assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
            assertThat(call("GET", "/api/rooms/1/slots/stream", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("AI 產生文案：同一使用者第 4 次 → 429")
    void aiDescription_overLimitPerUser_returns429() throws Exception {
        loginAs(1L);
        for (int i = 0; i < RateLimitFilter.AI_PER_USER; i++) {
            assertThat(call("POST", "/api/ai/room-description", "1.1.1.1").getStatus()).isEqualTo(200);
        }

        assertThat(call("POST", "/api/ai/room-description", "1.1.1.1").getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("AI 產生文案與 AI 推薦各自計算額度")
    void aiDescription_andRecommend_haveSeparateQuota() throws Exception {
        loginAs(1L);
        for (int i = 0; i <= RateLimitFilter.AI_PER_USER; i++) {
            call("POST", "/api/ai/room-description", "1.1.1.1");
        }

        assertThat(call("POST", "/api/ai/room-recommendations", "1.1.1.1").getStatus()).isEqualTo(200);
    }
}
