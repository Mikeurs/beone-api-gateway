package com.beigene.beone.gateway.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    private final DiscoveryClient discoveryClient;

    @Autowired
    public WebClientConfig(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Bean
    public WebClient webClient() {
        String serviceUrl = getServiceUrl("beone-management");
        return WebClient.builder()
                .baseUrl(serviceUrl)
                .build();
    }

    private String getServiceUrl(String serviceName) {
        return discoveryClient.getInstances(serviceName).stream()
                .findFirst()
                .map(instance -> "http://" + instance.getHost() + ":" + instance.getPort())
                .orElseThrow(() -> new RuntimeException("Service not found: " + serviceName));
    }
}