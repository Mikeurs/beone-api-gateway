package com.beigene.beone.gateway.filter.token;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.webclient.GroupResponse;
import com.beigene.beone.gateway.webclient.UserResponse;
import com.beigene.beone.gateway.service.CountryAccessService;
import com.beigene.beone.gateway.service.CountryAccessService.CountryAccessResult;
import com.beigene.beone.gateway.service.UserSpecService;
import com.beigene.beone.gateway.model.OptimizedUser;
import com.beigene.beone.gateway.filter.token.aad.AadAuthenticationProperties;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipal;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipalManager;
import com.beigene.beone.gateway.constant.Constants;
import com.beigene.beone.gateway.webclient.BeOneManagementWebClient;
import com.beigene.beone.gateway.util.JsonUtil;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.proc.BadJWTException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;

import java.text.ParseException;
import java.util.*;
import java.text.Normalizer;

@Slf4j
@Component
public class TokenValidatorGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<TokenValidatorConfig> {

    @Autowired
    private UserPrincipalManager principalManager;

    @Autowired
    private CountryAccessService countryAccessService;

    @Autowired
    private UserSpecService userSpecService;

    private final AadAuthenticationProperties globalConfig;

    private final BeOneManagementWebClient beOneManagementWebClient;

    public TokenValidatorGatewayFilterFactory(AadAuthenticationProperties globalConfig, BeOneManagementWebClient beOneManagementWebClient) {
        super(TokenValidatorConfig.class);
        this.globalConfig = globalConfig;

        this.beOneManagementWebClient = beOneManagementWebClient;
    }

    @Override
    public GatewayFilter apply(TokenValidatorConfig routeConfig) {
        TokenValidatorConfig mergedConfig = buildMergedConfig(routeConfig);
        final boolean enabled = !Boolean.FALSE.equals(mergedConfig.getEnabled());
        final List<PathPattern> ignoreUriPatterns = Collections.unmodifiableList(buildIgnoreUriPatterns(mergedConfig.getIgnoreUrls()));

        return (exchange, chain) -> {
            String targetUriPath = exchange.getRequest().getURI().getPath();
            log.info("##TokenValidatorGatewayFilterFactory## receive request, uri = {}", targetUriPath);
            if (!enabled) {
                log.info("##TokenValidatorGatewayFilterFactory## enable is false, not need to check token.");
                return goNext(exchange, chain);
            }
            if (isIgnoreURI(targetUriPath, ignoreUriPatterns)) {
                log.info("##TokenValidatorGatewayFilterFactory## is ignore uri, not need to check token.");
                return goNext(exchange, chain);
            }
            String aadIssuedBearerToken = Optional.of(exchange.getRequest())
                    .map(r -> r.getHeaders().get(HttpHeaders.AUTHORIZATION))
                    .flatMap(headers -> headers.stream().findFirst())
                    .map(String::trim)
                    .filter(s -> s.startsWith(Constants.BEARER_PREFIX))
                    .map(s -> s.replace(Constants.BEARER_PREFIX, ""))
                    .filter(principalManager::isTokenIssuedByAad)
                    .orElse(null);
            if (aadIssuedBearerToken == null) {
                log.info("##TokenValidatorGatewayFilterFactory## invalid token: token is null");
                return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
            }

            if (!principalManager.isTokenIssuedByAad(aadIssuedBearerToken)) {
                log.info("##TokenValidatorGatewayFilterFactory## invalid token: token is not issued by Aad");
                return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
            }
            try {
                final UserPrincipal userPrincipal = principalManager.buildUserPrincipal(aadIssuedBearerToken);
                log.info("## userPrincipal = {}", JsonUtil.serialize(userPrincipal));

                // Sanitize displayName to ensure it is safe for HTTP header usage
                String rawDisplayName = userPrincipal.getName();
                String safeDisplayName = sanitizeHeaderValue(rawDisplayName);

                User user = User.builder()
                        .displayName(safeDisplayName)
                        .mail(userPrincipal.getUserPrincipalName())
                        .userId(userPrincipal.getClaim("oid"))
                        .build();
                return beOneManagementWebClient.groupsAsync(JsonUtil.serialize(user))
                        .flatMap(apiResult -> {
                            if (apiResult.getCode().equalsIgnoreCase(ApiResult.OK)) {
                                List<GroupResponse> groupResponses = apiResult.getData();
                                if (groupResponses != null && !groupResponses.isEmpty()) {
                                    Set<Object> groupIds = new HashSet<>();
                                    for (GroupResponse groupResponse : groupResponses) {
                                        groupIds.add(groupResponse.getGroupId());
                                    }
                                    user.setGroupIds(groupIds);
                                }
                            }

                            return beOneManagementWebClient.userAsync(JsonUtil.serialize(user))
                                    .flatMap(userApiResult -> {
                                        UserResponse userResponse = null;
                                        CountryAccessResult accessResult = null;

                                        if (userApiResult.getCode().equalsIgnoreCase(ApiResult.OK)) {
                                            userResponse = userApiResult.getData();
                                            if (userResponse != null) {
                                                log.debug("response from user api: {}", userResponse);
                                                // 使用新的国家访问控制服务
                                                String usageLocation = userResponse.getUsageLocation();
                                                accessResult = countryAccessService.calculateCountryAccess(userResponse);
                                            }
                                        }

                                        // 保存引用以供后续使用
                                        final UserResponse finalUserResponse = userResponse;
                                        final CountryAccessResult finalAccessResult = accessResult == null ? CountryAccessResult.EMPTY : accessResult;

                                        ServerHttpRequest request = exchange.getRequest().mutate()
                                                .headers(httpHeaders -> {
                                                    // 向后兼容：保持原���的HEADER_USER
                                                    httpHeaders.add(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, JsonUtil.serialize(user));

                                                    // 新的下游传输：创建OptimizedUser并编码为Base64放在X-User-Spec中
                                                    OptimizedUser optimizedUser = createOptimizedUser(user, finalUserResponse, finalAccessResult);
                                                    String encodedUserSpec = userSpecService.encodeUserSpec(optimizedUser);

                                                    if (userSpecService.validateHeaderSize(encodedUserSpec)) {
                                                        httpHeaders.add("X-User-Spec", encodedUserSpec);
                                                        log.debug("Added X-User-Spec header with {} characters", encodedUserSpec.length());
                                                    } else {
                                                        log.warn("X-User-Spec header too large, skipping");
                                                    }
                                                }).build();
                                        Map<String, Object> attributes = new HashMap<>(userPrincipal.getClaims());
                                        attributes.put(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, user);
                                        putBeOneVariables(exchange, attributes);
                                        log.info("##TokenValidatorGatewayFilterFactory## token is valid, go next.");
                                        return chain.filter(exchange.mutate().request(request).build());
                                    });
                        });
            } catch (BadJWTException ex) {
                log.error("##TokenValidatorGatewayFilterFactory## token BadJWTException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
                // Invalid JWT. Either expired or not yet valid.
                return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
            } catch (ParseException | BadJOSEException | JOSEException ex) {
                log.error("##TokenValidatorGatewayFilterFactory## token ParseException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
                return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
            }
        };
    }

    TokenValidatorConfig buildMergedConfig(TokenValidatorConfig routeConfig) {
        TokenValidatorConfig mergedConfig = new TokenValidatorConfig();
        mergedConfig.setEnabled(Boolean.TRUE);

        Set<String> effectiveIgnoreUrls = new LinkedHashSet<>();
        if (globalConfig != null && globalConfig.getIgnoreUrls() != null) {
            effectiveIgnoreUrls.addAll(globalConfig.getIgnoreUrls());
        }

        if (routeConfig != null) {
            if (routeConfig.getEnabled() != null) {
                mergedConfig.setEnabled(routeConfig.getEnabled());
            }
            if (routeConfig.getIgnoreUrls() != null && !routeConfig.getIgnoreUrls().isEmpty()) {
                effectiveIgnoreUrls = new LinkedHashSet<>(routeConfig.getIgnoreUrls());
            }
        }

        mergedConfig.setIgnoreUrls(effectiveIgnoreUrls);
        return mergedConfig;
    }

    boolean isIgnoredByRouteConfig(String uri, TokenValidatorConfig routeConfig) {
        TokenValidatorConfig mergedConfig = buildMergedConfig(routeConfig);
        List<PathPattern> patterns = buildIgnoreUriPatterns(mergedConfig.getIgnoreUrls());
        return isIgnoreURI(uri, patterns);
    }

    /**
     * 创建用于下游传输的OptimizedUser对象
     */
    private OptimizedUser createOptimizedUser(User user, UserResponse userResponse, CountryAccessResult accessResult) {
        OptimizedUser.OptimizedUserBuilder builder = OptimizedUser.builder()
                .userId(user.getUserId())
                .displayName(user.getDisplayName())
                .mail(user.getMail())
                .groupIds(user.getGroupIds());

        if (userResponse != null){
            builder.userCountry(userResponse.getUsageLocation())
                    .displayName(userResponse.getDisplayName())
                    .mail(userResponse.getMail());
        }

        builder.accessMode(accessResult.getAccessMode().name().toLowerCase())
                .countries(accessResult.getCountries());


        return builder.build();
    }

    // Sanitize a value for safe inclusion in HTTP headers (remove CRLF, normalize diacritics to ASCII, remove remaining non-ASCII, fallback to Base64 if result empty)
    private String sanitizeHeaderValue(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("[\\r\\n]", " ").trim();
        // Normalize diacritics (e.g., é -> e)
        String normalized = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized;
        // Remove any remaining non-ASCII chars
//        String ascii = normalized.replaceAll("[^\\x20-\\x7E]", "");
//        if (ascii.isEmpty()) {
//            // Fallback: Base64 encode original cleaned value to preserve info safely
//            return Base64.getEncoder().encodeToString(cleaned.getBytes(StandardCharsets.UTF_8));
//        }
//        // Ensure we still strip problematic separator characters that may break header parsing
//        String unsafe = "\"(),<>@;:/\\[]?={}\t";
//        String sanitized = ascii.chars().filter(c -> unsafe.indexOf(c) < 0).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
//        return sanitized;
    }

}
