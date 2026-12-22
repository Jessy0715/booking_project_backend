package com.jessy.booking_project.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 部署在反向代理後面時，頻率限制要依「使用者的真實 IP」計算。
 *
 * <p>要經過真正的 Tomcat 才會套用 RemoteIpValve，所以用 RANDOM_PORT 而不是 MockMvc。
 * 測試從 127.0.0.1 連線，等同「請求來自內網的代理」，因此 X-Forwarded-For 會被採信。
 * 各測試用不同的 IP，避免共用記憶體內的計數。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ForwardedClientIpTest {

    private static final int AUTH_PER_IP = RateLimitFilter.AUTH_PER_IP;

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void differentForwardedIps_getSeparateQuota() throws Exception {
        for (int i = 0; i < AUTH_PER_IP; i++) {
            assertThat(login("203.0.113.10")).isNotEqualTo(429);
        }
        assertThat(login("203.0.113.10")).isEqualTo(429);

        // 同一個代理轉來的另一位使用者，不受上一位用完額度影響
        assertThat(login("203.0.113.11")).isNotEqualTo(429);
    }

    @Test
    void spoofedForwardedFor_cannotBypassLimit() throws Exception {
        // 使用者自己塞假的 X-Forwarded-For，代理會把真實 IP 接在最後面。
        // 每次換假 IP 也沒用：計算的是代理接上的那個真實 IP。
        for (int i = 0; i < AUTH_PER_IP; i++) {
            assertThat(login("198.51.100." + i + ", 203.0.113.20")).isNotEqualTo(429);
        }
        assertThat(login("198.51.100.99, 203.0.113.20")).isEqualTo(429);
    }

    private int login(String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("{\"account\":\"rate-limit-test\",\"password\":\"x\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
