package com.beigene.beone.gateway.filter.permission;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Data
public class PermissionValidatorProperties implements AbstractValidatorProperties {
    private Set<String> ignoreUrls;
    private String applicationId;
}
