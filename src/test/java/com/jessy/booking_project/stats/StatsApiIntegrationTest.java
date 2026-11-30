package com.jessy.booking_project.stats;

import com.jessy.booking_project.auth.User;
import com.jessy.booking_project.security.JwtTokenProvider;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.Filter;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 統計端點的整合測試（接真的資料庫，只讀不寫）：
 * 權限規則、分組 JPQL、交易隔離層級都要實際跑過，mock 的單元測試測不到。
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class StatsApiIntegrationTest {

    private static final String URL = "/api/admin/stats";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilterChain;
    @Autowired
    private JwtTokenProvider jwtTokenProvider;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(securityFilterChain)
                .build();
    }

    /** 過濾器只看 token 內容、不查使用者表，所以不需要真實帳號。 */
    private MockHttpServletRequestBuilder getAs(String role) {
        User user = User.builder().id(999L).account("stats-test").role(role).build();
        return get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.generateToken(user));
    }

    @Test
    @DisplayName("沒帶 token 回 401")
    void getStats_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("請先登入"));
    }

    @Test
    @DisplayName("一般使用者回 403")
    void getStats_asNormalUser_returns403() throws Exception {
        mockMvc.perform(getAs(User.ROLE_USER))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("權限不足"));
    }

    @Test
    @DisplayName("admin 拿到包在 ApiResponse 裡的統計")
    void getStats_asAdmin_returnsWrappedDashboard() throws Exception {
        mockMvc.perform(getAs(User.ROLE_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bookings.total").isNumber())
                .andExpect(jsonPath("$.data.from").isString())
                .andExpect(jsonPath("$.data.to").isString())
                .andExpect(jsonPath("$.data.revenue.estimated").isNumber())
                .andExpect(jsonPath("$.data.rooms").isArray())
                .andExpect(jsonPath("$.data.timeSlots.length()").value(3))
                .andExpect(jsonPath("$.data.timeSlots[0].timeSlot").value("morning"));
    }

    @Test
    @DisplayName("起始日晚於結束日回 400 與中文訊息")
    void getStats_whenFromAfterTo_returns400() throws Exception {
        mockMvc.perform(getAs(User.ROLE_ADMIN).param("from", "2026-11-20").param("to", "2026-11-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("起始日期不能晚於結束日期"));
    }

    @Test
    @DisplayName("有給期間時回應帶回同一個期間")
    void getStats_withRange_echoesRange() throws Exception {
        mockMvc.perform(getAs(User.ROLE_ADMIN).param("from", "2026-10-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.from").value("2026-10-01"))
                .andExpect(jsonPath("$.data.to").value("2026-12-31"));
    }

    @Test
    @DisplayName("不論資料量多少，只發 2 次 SQL（期間內分組筆數 + 場地）")
    void getStats_asAdmin_runsTwoStatements() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(getAs(User.ROLE_ADMIN)).andExpect(status().isOk());

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }
}
