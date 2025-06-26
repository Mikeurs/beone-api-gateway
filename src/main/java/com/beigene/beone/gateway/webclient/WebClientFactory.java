package com.beigene.beone.gateway.webclient;

import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class WebClientFactory {

    private final DiscoveryClient discoveryClient;

    public WebClientFactory(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    public WebClient createWebClient(String serviceName) {
        String serviceUrl = getServiceUrl(serviceName);
        return WebClient.builder()
                .baseUrl(serviceUrl)
                .build();
    }

    public WebClient createExternalWebClient(String baseUrl) {
        return WebClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    private String getServiceUrl(String serviceName) {
        return discoveryClient.getInstances(serviceName).stream()
                .findFirst()
                .map(instance -> "http://" + instance.getHost() + ":" + instance.getPort())
                .orElseThrow(() -> new RuntimeException("Service not found: " + serviceName));
    }
}