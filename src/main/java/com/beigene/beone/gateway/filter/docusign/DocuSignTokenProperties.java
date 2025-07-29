package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
@ConfigurationProperties(prefix = "spring.cloud.gateway.docusign")
@Data
public class DocuSignTokenProperties implements AbstractValidatorProperties {
    private Set<String> ignoreUrls;
    private String clientId;
    private String userEmail;
}