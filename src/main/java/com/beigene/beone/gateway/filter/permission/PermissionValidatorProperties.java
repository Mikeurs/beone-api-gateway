package com.beigene.beone.gateway.filter.permission;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.Set;

@Configuration
@ConfigurationProperties(prefix = "spring.cloud.gateway.permission-validator")
@Data
public class PermissionValidatorProperties implements AbstractValidatorProperties {
    private Set<String> ignoreUrls;
    private String applicationId;
    // 缓存TTL秒（滑动过期），默认60秒
    private int flatCacheTtlSeconds = 60;
    // 最大缓存条目数（按 用���+应用 维度）
    private int flatCacheMaxEntries = 1000;
}
