package com.beigene.beone.gateway.filter.permission;

import com.beigene.beone.framework.constant.model.Constants;
import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.webclient.ResourceResponse;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.webclient.BeOneManagementWebClient;
import com.beigene.beone.gateway.util.JsonUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class PermissionValidatorGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<PermissionValidatorProperties> {
    private final BeOneManagementWebClient beOneManagementWebClient;

    public PermissionValidatorGatewayFilterFactory(PermissionValidatorProperties config, BeOneManagementWebClient beOneManagementWebClient) {
        super(PermissionValidatorProperties.class, config);
        this.beOneManagementWebClient = beOneManagementWebClient;
    }

    @Override
    public GatewayFilter apply(PermissionValidatorProperties config) {
        return (exchange, chain) -> {
            String targetUriPath = exchange.getRequest().getURI().getPath();
            log.info("##PermissionValidatorGatewayFilterFactory## receive request, uri = {}", targetUriPath);
            if (isIgnoreURI(targetUriPath) || nacosJSonConfigIgnoreURi(config, targetUriPath)) {
                log.info("##PermissionValidatorGatewayFilterFactory## is ignore uri, not need to check permission.");
                return goNext(exchange, chain);
            }
            PathContainer pathContainer = PathContainer.parsePath(targetUriPath, PathContainer.Options.HTTP_PATH);
            String requestURI = pathContainer.subPath(2).value();
            String applicationId = config.getApplicationId();
            User user = (User) getBeOneVariable(exchange, Constants.HEADER_USER);
            log.info("##PermissionValidatorGatewayFilterFactory## checking permission for user: {}, applicationId: {}, uri: {}", user.getUserId(), applicationId, requestURI);
            return beOneManagementWebClient.getPermissions(applicationId, JsonUtil.serialize(user))
                    .flatMap(permissionResult -> {
                        if ("OK".equalsIgnoreCase(permissionResult.getMessage()) || "000000".equalsIgnoreCase(permissionResult.getCode())) {
                            PathPatternParser parser = PathPatternParser.defaultInstance;
                            PathPattern parse = parser.parse(targetUriPath);
                            if (checkPermission(parse, permissionResult.getData())) {
                                log.info("##PermissionValidatorGatewayFilterFactory## permission check pass, uri = {}", targetUriPath);
                                return chain.filter(exchange);
                            }
                        }

                        log.info("##PermissionValidatorGatewayFilterFactory## permission check failed, uri = {}", targetUriPath);
                        return responseInvalidRequest(exchange, ResultCodeEnum.FORBIDDEN);
                    })
                    .onErrorResume(error -> {
                        log.error("#PermissionValidatorGatewayFilterFactory## Error occurred while checking permissions: ", error);
                        return responseInvalidRequest(exchange, ResultCodeEnum.INTERNAL_SERVER_ERROR);
                    });
        };
    }

    private boolean checkPermission(PathPattern targetPattern, List<ResourceResponse> resourceResponses) {
        // Check for null or empty resource responses upfront
        if (resourceResponses == null || resourceResponses.isEmpty()) {
            return false;
        }

        // Iterate over the list of resource responses
        for (ResourceResponse resourceResponse : resourceResponses) {
            // Check if resourceUrl is not null and matches the URI
            if (resourceResponse.getResourceUrl() != null) {
                PathPattern resourcePathPattern = PathPatternParser.defaultInstance.parse(resourceResponse.getResourceUrl());

                // Match the path pattern
                if (resourcePathPattern.matches(PathContainer.parsePath(targetPattern.getPatternString(), PathContainer.Options.HTTP_PATH))) {
                    return true; // If a resource matches, return true
                }
            }

            // Recursively check in children resources
            if (resourceResponse.getChildren() != null && !resourceResponse.getChildren().isEmpty()) {
                // Recursively check permissions on children
                if (checkPermission(targetPattern, resourceResponse.getChildren())) {
                    return true; // If any child matches, return true
                }
            }
        }
        return false; // No matches found
    }

    private boolean nacosJSonConfigIgnoreURi(PermissionValidatorProperties jsonConfig,String uri) {
        List<PathPattern> ignorePatterns = new ArrayList<>();

        // 将所有忽略的 URL 字符串解析为 PathPattern
        jsonConfig.getIgnoreUrls().forEach(ignoreUrl -> {
            PathPatternParser parser = PathPatternParser.defaultInstance;
            PathPattern pattern = parser.parse(ignoreUrl);
            ignorePatterns.add(pattern);
        });

        // 使用解析得到的 PathPattern 列表进行匹配
        return ignorePatterns.stream()
                .anyMatch(pattern -> pattern.matches(PathContainer.parsePath(uri, PathContainer.Options.HTTP_PATH)));
    }
}
