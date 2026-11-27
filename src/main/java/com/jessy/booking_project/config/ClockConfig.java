package com.jessy.booking_project.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 「現在是幾號」的來源。做成 Bean 是為了讓測試能固定時間，測跨月邊界。
 *
 * <p>時區固定台北：攝影棚在台灣，部署主機通常是 UTC，用主機時區會讓每月 1 日早上仍算成上個月。
 */
@Configuration
public class ClockConfig {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Taipei");

    @Bean
    public Clock clock() {
        return Clock.system(BUSINESS_ZONE);
    }
}
