package com.beigene.beone.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Configuration properties for country access control
 * Simplified configuration for better extensibility
 */
@Data
@Component
@ConfigurationProperties(prefix = "beone.gateway.allowed-countries")
public class CountryAllowedConfigProperties {

    /**
     * Country access restrictions configuration
     * Key: source country code (e.g., "CN")
     * Value: list of restricted countries (e.g., ["US"])
     */
    private Map<String, Set<String>> restrictions = new HashMap<>();

    /**
     * Default access mode when no specific restriction is found
     * Supported modes: restricted, allowed, none, user_only, empty
     */
    private String defaultMode = "user_only";
}
