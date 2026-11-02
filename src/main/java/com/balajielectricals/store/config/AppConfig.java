package com.balajielectricals.store.config;

import com.balajielectricals.store.service.PricingService;
import com.balajielectricals.store.service.StoreHoursService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AppConfig {

    /** Always UTC; code converts to IST explicitly. Tests can replace this bean with a fixed clock. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    StoreHoursService storeHoursService(Clock clock) {
        return new StoreHoursService(clock);
    }

    @Bean
    PricingService pricingService() {
        return new PricingService();
    }
}
