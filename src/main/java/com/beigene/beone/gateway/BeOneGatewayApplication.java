package com.beigene.beone.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.beigene.beone.gateway.facade")
@EnableScheduling
public class BeOneGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(BeOneGatewayApplication.class, args);
    }
}
