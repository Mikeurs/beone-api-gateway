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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
@Component
public class PermissionValidatorGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<PermissionValidatorProperties> {
    private final BeOneManagementWebClient beOneManagementWebClient;
    private final ConcurrentMap<String, PathPattern> patternCache = new ConcurrentHashMap<>();
    private final PathPatternParser patternParser = PathPatternParser.defaultInstance;
    private final FlatResourcePermissionCache flatResourcePermissionCache; // 新增缓存依赖

    public PermissionValidatorGatewayFilterFactory(PermissionValidatorProperties config, BeOneManagementWebClient beOneManagementWebClient, FlatResourcePermissionCache flatResourcePermissionCache) {
        super(PermissionValidatorProperties.class, config);
        this.beOneManagementWebClient = beOneManagementWebClient;
        this.flatResourcePermissionCache = flatResourcePermissionCache;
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
            /*String requestURI;
            if (pathContainer.elements().size() > 2) {
                requestURI = pathContainer.subPath(2).value();
            } else {
                requestURI = pathContainer.value();
            }
            if (!requestURI.startsWith("/")) {
                requestURI = "/" + requestURI;
            }*/
            PathContainer requestPath = PathContainer.parsePath(targetUriPath, PathContainer.Options.HTTP_PATH);
            String applicationId = config.getApplicationId();
            User user = (User) getBeOneVariable(exchange, Constants.HEADER_USER);
            String userId = "" + user.getUserId();
            String cacheKey = applicationId + ":" + userId;

            // 从缓存获取
            List<ResourceResponse> cached = flatResourcePermissionCache.get(cacheKey);
            if (cached != null) {
                boolean pass = checkPermission(requestPath, cached);
                log.info("##PermissionValidatorGatewayFilterFactory## used cached flat permissions, pass={}, uri={}", pass, targetUriPath);
                if (pass) {
                    return chain.filter(exchange);
                }
                return responseInvalidRequest(exchange, ResultCodeEnum.FORBIDDEN);
            }

            // 无缓存远程获取并写入缓存
            return beOneManagementWebClient.getActionsFlat(applicationId, JsonUtil.serialize(user))
                    .flatMap(permissionResult -> {
                        List<ResourceResponse> data = permissionResult.getData();
                        if (("OK".equalsIgnoreCase(permissionResult.getMessage()) || "000000".equalsIgnoreCase(permissionResult.getCode()))
                                && data != null && !data.isEmpty()) {
                            flatResourcePermissionCache.put(cacheKey, data);
                            if (checkPermission(requestPath, data)) {
                                log.info("##PermissionValidatorGatewayFilterFactory## remote permission check pass and cached, uri = {}", targetUriPath);
                                return chain.filter(exchange);
                            }
                        }
                        log.info("##PermissionValidatorGatewayFilterFactory## remote permission check failed, uri = {}", targetUriPath);
                        return responseInvalidRequest(exchange, ResultCodeEnum.FORBIDDEN);
                    })
                    .onErrorResume(error -> {
                        log.error("#PermissionValidatorGatewayFilterFactory## Error occurred while checking permissions: ", error);
                        return responseInvalidRequest(exchange, ResultCodeEnum.INTERNAL_SERVER_ERROR);
                    });
        };
    }

    // 平铺资源列表匹配，无需递归 (包级可见，便于测试)
    boolean checkPermission(PathContainer requestPath, List<ResourceResponse> resources) {
        if (resources == null || resources.isEmpty()) {
            return false;
        }
        String requestValue = requestPath.value();
        for (ResourceResponse resource : resources) {
            String url = normalizeResourcePattern(resource.getResourceUrl());
            if (url == null) {
                continue;
            }
            // 简单路径（无通配符）快速匹配
            if (!hasWildcard(url) && url.equals(requestValue)) {
                return true;
            }
            PathPattern pattern = patternCache.get(url);
            if (pattern == null) {
                try {
                    pattern = patternParser.parse(url);
                    patternCache.put(url, pattern);
                } catch (IllegalArgumentException ex) {
                    log.warn("Invalid resource pattern skipped: {}", url);
                    continue;
                }
            }
            if (pattern.matches(requestPath)) {
                return true;
            }
        }
        return false;
    }

    // 测试辅助：缓存大小
    int patternCacheSize() {
        return patternCache.size();
    }

    static boolean hasWildcard(String p) {
        if (p == null) return false;
        return p.indexOf('*') >= 0 || p.indexOf('{') >= 0 || p.indexOf('?') >= 0; // {? for path vars rarely}
    }

    // 规范化资源模式：去除查询串、重复斜杠、移除末尾斜杠(根除外)，确保前导斜杠存在
    static String normalizeResourcePattern(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        int qIdx = raw.indexOf('?');
        if (qIdx >= 0) {
            raw = raw.substring(0, qIdx);
        }
        // 去除首尾空白
        raw = raw.trim();
        if (raw.isEmpty()) {
            return null;
        }
        // 替换多重斜杠
        raw = raw.replaceAll("/{2,}", "/");
        // 添加前导斜杠
        if (!raw.startsWith("/")) {
            raw = "/" + raw;
        }
        // 移除末尾斜杠（根路径除外）
        if (raw.length() > 1 && raw.endsWith("/")) {
            raw = raw.substring(0, raw.length() - 1);
        }
        return raw;
    }

    private boolean nacosJSonConfigIgnoreURi(PermissionValidatorProperties jsonConfig,String uri) {
        List<PathPattern> ignorePatterns = new ArrayList<>();
        PathPatternParser parser = new PathPatternParser();
        parser.setCaseSensitive(false); // 设置为大小写不敏感
        // 将所有忽略的 URL 字符串解析为 PathPattern
        jsonConfig.getIgnoreUrls().forEach(ignoreUrl -> {
            PathPattern pattern = parser.parse(ignoreUrl);
            ignorePatterns.add(pattern);
        });

        // 使用解析得到的 PathPattern 列表进行匹配
        return ignorePatterns.stream()
                .anyMatch(pattern -> pattern.matches(PathContainer.parsePath(uri, PathContainer.Options.HTTP_PATH)));
    }
}
