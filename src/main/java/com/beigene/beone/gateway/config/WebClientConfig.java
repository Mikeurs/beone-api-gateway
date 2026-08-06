package com.beigene.beone.gateway.config;

import com.beigene.beone.gateway.webclient.WebClientFactory;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WebClientConfig {

    private final DiscoveryClient discoveryClient;

    public WebClientConfig(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Bean
    public WebClientFactory webClientFactory() {
        return new WebClientFactory(discoveryClient);
    }
}