package com.jessy.booking_project.config;

import com.jessy.booking_project.security.JwtAuthenticationFilter;
import com.jessy.booking_project.security.RateLimitFilter;
import com.jessy.booking_project.security.RestAccessDeniedHandler;
import com.jessy.booking_project.security.RestAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Clock;

/** 7c 版本：依契約分成公開 / 需登入 / 需 admin 三類。 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final Clock clock;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 純 API + JWT，沒有瀏覽器表單送出，不需要 CSRF token
                .csrf(csrf -> csrf.disable())
                // 沿用 CorsConfig 的設定
                .cors(Customizer.withDefaults())
                // 不建 session，每個請求靠 token 自證身分
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Filter 層丟出的 401/403，@RestControllerAdvice 攔不到，要在這裡接
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))

                .authorizeHttpRequests(auth -> auth

                        // 需登入：logout 語意上代表「你正處於登入狀態」，沒帶 token / token 過期直接 401。
                        // 順序要排在下面的 /api/auth/** permitAll 之前 —— matcher 先符合先套用。
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                        // 公開：登入註冊本身不能要求登入，否則永遠進不來
                        .requestMatchers("/api/auth/**").permitAll()
                        // 需登入：評價預約。「只能評價自己的」在 ReviewService 檢查
                        .requestMatchers(HttpMethod.POST, "/api/bookings/*/review").authenticated()
                        // 公開：首頁、場地介紹頁、預約日曆、場地評價列表（/api/rooms/{id}/reviews）都是未登入可看
                        .requestMatchers(HttpMethod.GET, "/api/rooms/**").permitAll()
                        // 公開：API 文件
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // 公開：上傳後的圖片，<img src> 不會帶 token
                        .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()

                        // 後台：上傳圖片（目前只有場地表單用得到）
                        .requestMatchers(HttpMethod.POST, "/api/uploads/**").hasRole("ADMIN")
                        // Demo 資料重置：放行，但 Controller 自己驗 X-Reset-Key。
                        // 不走 JWT 是因為外部 cron 服務沒辦法每小時換 token
                        .requestMatchers(HttpMethod.POST, "/api/demo/reset").permitAll()
                        // 需登入：AI 場地推薦。一般會員可用（不限 admin），但要登入才能呼叫，避免匿名刷費用。
                        // 要排在下面 /api/ai/** 的 admin 規則之前
                        .requestMatchers(HttpMethod.POST, "/api/ai/room-recommendations").authenticated()
                        // 後台：AI 生成。每次呼叫都真的花錢，不能開放
                        .requestMatchers(HttpMethod.POST, "/api/ai/**").hasRole("ADMIN")
                        // 後台：場地的新增／修改／刪除
                        .requestMatchers(HttpMethod.POST, "/api/rooms").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/rooms/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/rooms/**").hasRole("ADMIN")
                        // 後台：/api/admin 底下一律限 admin（目前是儀表板統計，含營收）
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 需登入：下載行事曆檔。「只能下載自己的」在 BookingService 檢查
                        .requestMatchers(HttpMethod.GET, "/api/bookings/*/calendar.ics").authenticated()
                        // 需登入：我的收藏。身分取自 token，只能動自己的收藏
                        .requestMatchers("/api/favorites/**").authenticated()
                        // 需登入：站內通知。身分取自 token，只能看／改自己的
                        .requestMatchers("/api/notifications/**").authenticated()
                        // 後台：審核預約
                        .requestMatchers(HttpMethod.PATCH, "/api/bookings/**").hasRole("ADMIN")
                        // 其餘一律需要登入
                        .anyRequest().authenticated())

                // 放在帳密驗證 filter 之前：先讓 token 建立身分，後面規則才有東西可以判斷
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // 排在 JWT 之後：AI 推薦要依使用者限流，得先有身分。不註冊成 Bean，原因見 RateLimitFilter
                .addFilterAfter(new RateLimitFilter(clock), JwtAuthenticationFilter.class);

        return http.build();
    }
}
