package com.beigene.beone.gateway.filter.token;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.facade.BeOneManagementFacade;
import com.beigene.beone.gateway.facade.GroupResponse;
import com.beigene.beone.gateway.filter.token.aad.AadAuthenticationProperties;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipal;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipalManager;
import com.beigene.beone.gateway.constant.Constants;
import com.beigene.beone.gateway.service.impl.BeOneManagementWebClient;
import com.beigene.beone.gateway.util.JsonUtil;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.proc.BadJWTException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.util.*;

@Slf4j
@Component
public class TokenValidatorGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<AadAuthenticationProperties> {

    @Autowired
    private UserPrincipalManager principalManager;

    private BeOneManagementWebClient beOneManagementWebClient;


    public TokenValidatorGatewayFilterFactory(AadAuthenticationProperties config, BeOneManagementWebClient beOneManagementWebClient) {
        super(AadAuthenticationProperties.class, config);
        this.beOneManagementWebClient = beOneManagementWebClient;
    }

    @Override
    public GatewayFilter apply(AadAuthenticationProperties config) {
        return (exchange, chain) -> {
            String targetUriPath = exchange.getRequest().getURI().getPath();
            log.info("##TokenValidatorGatewayFilterFactory## receive request, uri = {}", targetUriPath);
            if (isIgnoreURI(targetUriPath)) {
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

                User user = User.builder()
                        .displayName(userPrincipal.getName())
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

                            ServerHttpRequest request = exchange.getRequest().mutate()
                                    .headers(httpHeaders -> httpHeaders.add(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, JsonUtil.serialize(user))).build();
                            Map<String, Object> attributes = new HashMap<>(userPrincipal.getClaims());
                            attributes.put(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, user);
                            putBeOneVariables(exchange, attributes);
                            log.info("##TokenValidatorGatewayFilterFactory## token is valid, go next.");
                            return chain.filter(exchange.mutate().request(request).build());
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



}
