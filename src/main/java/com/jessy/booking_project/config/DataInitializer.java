package com.jessy.booking_project.config;

import com.jessy.booking_project.auth.AuthService;
import com.jessy.booking_project.auth.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * 啟動時確保系統有可用的帳號。
 *
 * <p>register 只會建 user 角色，沒有這段的話清庫後就沒有人能登入後台。
 * 場地與預約的種子資料由 Demo 重置流程負責（見 demo/DemoResetService）。
 * admin 密碼由 {@code app.admin.password}（環境變數 ADMIN_PASSWORD）決定，沒設定才用本機預設。
 */
@Slf4j
@Component
public class DataInitializer implements CommandLineRunner {

    /** Demo 站的公開帳號，寫在 README 給訪客用。 */
    public static final String DEMO_USER_ACCOUNT = "demo";
    public static final String DEMO_USER_PASSWORD = "demo1234";

    public static final String ADMIN_ACCOUNT = "admin";
    /** 只給本機開發用。程式碼是公開的，正式環境一定要用 ADMIN_PASSWORD 蓋掉。 */
    static final String LOCAL_ADMIN_PASSWORD = "admin1234";

    private final AuthService authService;
    private final String adminPassword;

    public DataInitializer(AuthService authService,
                           @Value("${app.admin.password:}") String adminPassword) {
        this.authService = authService;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        // admin 能改整個網站、會花 AI 與圖片額度，密碼不能公開：有設定就以設定為準（已存在也會改成這組）
        if (adminPassword.isBlank()) {
            log.warn("未設定 ADMIN_PASSWORD：admin 使用公開的本機預設密碼，正式環境務必設定");
            authService.ensureUser(ADMIN_ACCOUNT, LOCAL_ADMIN_PASSWORD, User.ROLE_ADMIN);
        } else {
            authService.ensureUserWithPassword(ADMIN_ACCOUNT, adminPassword, User.ROLE_ADMIN);
        }
        // demo 密碼寫死是刻意的：帳號本來就公開給訪客，每天還會重置
        authService.ensureUser(DEMO_USER_ACCOUNT, DEMO_USER_PASSWORD, User.ROLE_USER);
    }
}
