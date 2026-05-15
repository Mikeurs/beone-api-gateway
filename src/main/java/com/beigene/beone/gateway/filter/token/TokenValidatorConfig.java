package com.beigene.beone.gateway.filter.token;

import com.beigene.beone.gateway.filter.AbstractValidatorProperties;
import lombok.Data;

import java.util.Set;

@Data
public class TokenValidatorConfig implements AbstractValidatorProperties {

    /** 开关：是否启用 */
    private Boolean enabled = Boolean.TRUE;
    private Set<String> ignoreUrls;
}
