package com.jessy.booking_project.security;

import jakarta.servlet.AsyncListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
    @DisplayName("場地搜尋：未超過上限 → 全部放行")
    void search_withinLimit_passes() throws Exception {
        for (int i = 0; i < RateLimitFilter.SEARCH_PER_IP; i++) {
            assertThat(call("GET", "/api/rooms", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("場地搜尋：超過上限 → 429、中文訊息、帶 Retry-After")
    void search_overLimit_returns429() throws Exception {
        for (int i = 0; i < RateLimitFilter.SEARCH_PER_IP; i++) {
            call("GET", "/api/rooms", "1.1.1.1");
        }

        MockHttpServletResponse response = call("GET", "/api/rooms", "1.1.1.1");

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo("{\"success\":false,\"message\":\"" + LIMIT_MESSAGE + "\"}");
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
    }

    @Test
    @DisplayName("場地搜尋：不同 IP 各自計算")
    void search_differentIp_isIndependent() throws Exception {
        for (int i = 0; i < RateLimitFilter.SEARCH_PER_IP; i++) {
            call("GET", "/api/rooms", "1.1.1.1");
        }

        assertThat(call("GET", "/api/rooms", "2.2.2.2").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("時間窗過後額度重置")
    void search_afterWindow_resets() throws Exception {
        for (int i = 0; i <= RateLimitFilter.SEARCH_PER_IP; i++) {
            call("GET", "/api/rooms", "1.1.1.1");
        }

        clock.advance(RateLimitFilter.WINDOW);

        assertThat(call("GET", "/api/rooms", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("場地詳情 GET /api/rooms/1 不在搜尋限流範圍")
    void roomDetail_isNotLimited() throws Exception {
        for (int i = 0; i < RateLimitFilter.SEARCH_PER_IP + 5; i++) {
            assertThat(call("GET", "/api/rooms/1", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("登入：超過上限 → 429；註冊與登入各自計數")
    void login_overLimit_returns429_registerIndependent() throws Exception {
        for (int i = 0; i < RateLimitFilter.AUTH_PER_IP; i++) {
            assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        }

        assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(429);
        assertThat(call("POST", "/api/auth/register", "1.1.1.1").getStatus()).isEqualTo(200);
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
    @DisplayName("SSE：同一 IP 同時連線超過上限 → 429；連線結束後可再連")
    void slotStream_overConcurrentLimit_returns429_thenReleases() throws Exception {
        List<AsyncListener> listeners = new ArrayList<>();
        for (int i = 0; i < RateLimitFilter.SSE_CONNECTIONS_PER_IP; i++) {
            openStream("1.1.1.1", listeners);
        }

        MockHttpServletResponse rejected = call("GET", "/api/rooms/1/slots/stream", "1.1.1.1");
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(call("GET", "/api/rooms/1/slots/stream", "2.2.2.2").getStatus()).isEqualTo(200);

        listeners.get(0).onComplete(null);

        assertThat(openStream("1.1.1.1", listeners).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("SSE：串流沒進入非同步（例如 404）→ 立刻歸還名額")
    void slotStream_syncFinish_releasesImmediately() throws Exception {
        for (int i = 0; i < RateLimitFilter.SSE_CONNECTIONS_PER_IP * 2; i++) {
            assertThat(call("GET", "/api/rooms/1/slots/stream", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }

    /** 模擬 SseEmitter：請求進入非同步，名額要等 onComplete 才歸還。 */
    private MockHttpServletResponse openStream(String ip, List<AsyncListener> listeners) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/rooms/1/slots/stream");
        request.setRemoteAddr(ip);
        request.setAsyncSupported(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> req.startAsync());
        MockAsyncContext context = (MockAsyncContext) request.getAsyncContext();
        listeners.add(context.getListeners().get(0));
        return response;
    }
}
