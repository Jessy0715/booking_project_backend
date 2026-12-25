package com.jessy.booking_project.config;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.jessy.booking_project.auth.AuthService;
import com.jessy.booking_project.auth.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DataInitializerTest {

    private final AuthService authService = mock(AuthService.class);

    @Test
    @DisplayName("有設定 ADMIN_PASSWORD → admin 密碼以設定為準，不用公開的預設密碼")
    void configuredPassword_isEnforced() throws Exception {
        new DataInitializer(authService, "prod-secret").run();

        verify(authService).ensureUserWithPassword("admin", "prod-secret", User.ROLE_ADMIN);
        verify(authService, never()).ensureUser(eq("admin"), anyString(), anyString());
    }

    @Test
    @DisplayName("沒設定 → 只在 admin 不存在時用本機預設密碼建立")
    void blankPassword_fallsBackToLocalDefault() throws Exception {
        new DataInitializer(authService, "").run();

        verify(authService).ensureUser("admin", DataInitializer.LOCAL_ADMIN_PASSWORD, User.ROLE_ADMIN);
        verify(authService, never()).ensureUserWithPassword(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("demo 帳號照舊建立")
    void demoUser_isAlwaysEnsured() throws Exception {
        new DataInitializer(authService, "prod-secret").run();

        verify(authService).ensureUser(
                DataInitializer.DEMO_USER_ACCOUNT, DataInitializer.DEMO_USER_PASSWORD, User.ROLE_USER);
    }
}
