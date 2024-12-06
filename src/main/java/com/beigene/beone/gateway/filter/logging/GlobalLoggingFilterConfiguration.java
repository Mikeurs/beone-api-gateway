package com.beigene.beone.gateway.filter.logging;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GlobalLoggingFilterConfiguration {

    @Bean
    public GlobalLoggingFilter globalLoggingFilter() {
        return new GlobalLoggingFilter();
    }
}
