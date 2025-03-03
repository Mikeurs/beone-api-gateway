package com.beigene.beone.gateway.filter.token.aad;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
@ConfigurationProperties(prefix = "spring.cloud.gateway.default-filters.args")
@Data
public class AadAuthenticationProperties implements AbstractValidatorProperties {
    private Set<String> ignoreUrls;
    private String activeDirectoryEndpoint = "https://login.microsoftonline.com/";
    private String tenantId;
    private String clientId;
    private String objectId;
    private String SecretId;
    private String clientSecret;

}
