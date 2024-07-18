package com.beigene.beone.gateway.aad;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
@ConfigurationProperties(prefix = "beone.gateway.authorization")
@Data
public class AadAuthenticationProperties {
    private Set<String> ignoreUrls;
    private String activeDirectoryEndpoint = "https://login.microsoftonline.com/";
    private String tenantId;
    private String clientId;
    private String objectId;
    private String SecretId;
    private String clientSecret;

}
