package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

@Configuration
@ConfigurationProperties(prefix = "spring.cloud.gateway.permission-validator")
@Data
public class DocuSignTokenProperties {
    private String clientId = "93cd1db1-c031-4cbf-be23-896253bdefd7";
    private String userEmail = "ded8288d-1dcd-42c9-a113-4d63cff74c60";
}