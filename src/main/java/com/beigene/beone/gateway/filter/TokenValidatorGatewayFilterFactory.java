package com.beigene.beone.gateway.filter;

import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.aad.AadAuthenticationProperties;
import com.beigene.beone.gateway.aad.UserPrincipal;
import com.beigene.beone.gateway.aad.UserPrincipalManager;
import com.beigene.beone.gateway.constant.Constants;
import com.beigene.beone.gateway.util.JsonUtil;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.proc.BadJWTException;
import lombok.extern.slf4j.Slf4j;
import org.apache.logging.log4j.util.Base64Util;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
public class TokenValidatorGatewayFilterFactory extends AbstractGatewayFilterFactory<AadAuthenticationProperties> {

    private AadAuthenticationProperties config;

    @Autowired
    private UserPrincipalManager principalManager;

    public TokenValidatorGatewayFilterFactory(AadAuthenticationProperties config) {
        super(AadAuthenticationProperties.class);
        this.config = config;
    }

    @Override
    public GatewayFilter apply(AadAuthenticationProperties config) {
        return (exchange, chain) -> {
            String targetUriPath = exchange.getRequest().getURI().getPath();
            if (isIgnoreURI(targetUriPath)) {
                log.info("## 跳过 身份验证, targetUriPath={}", targetUriPath);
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
                log.info("## 无效的token = null, targetUriPath= {}", targetUriPath);
                return responseInvalidToken(exchange, chain);
            }

            if (!principalManager.isTokenIssuedByAad(aadIssuedBearerToken)) {
                log.info("## token 无效, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath);
                return responseInvalidToken(exchange, chain);
            }
            try {
                final UserPrincipal userPrincipal = principalManager.buildUserPrincipal(aadIssuedBearerToken);

                log.info("## userPrincipal = {}", JsonUtil.serialize(userPrincipal));
                User user = User.builder()
                        .displayName(URLEncoder.encode(userPrincipal.getName(), StandardCharsets.UTF_8).replace("+", " "))
                        .mail(userPrincipal.getUserPrincipalName())
                        .userId(userPrincipal.getClaim("oid"))
                        .build();
                ServerHttpRequest request = exchange.getRequest().mutate()
                        .headers(httpHeaders -> httpHeaders.add(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, JsonUtil.serialize(user))).build();
                log.info("## token 校验通过! 参数 token = {}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath);
                return chain.filter(exchange.mutate().request(request).build());

            } catch (BadJWTException ex) {
                log.error("## token BadJWTException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
                // Invalid JWT. Either expired or not yet valid.
                return responseInvalidToken(exchange, chain);
            } catch (ParseException | BadJOSEException | JOSEException ex) {
                log.error("## token ParseException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
                return responseInvalidToken(exchange, chain);
            }
        };
    }

    private Mono<Void> responseInvalidToken(ServerWebExchange exchange, GatewayFilterChain chain) {
        log.info("## responseInvalidToken");
        ServerHttpResponse response = exchange.getResponse();
        DataBuffer bodyDataBuffer = response.bufferFactory().wrap("{ \"code\":\"401\", \"message\":\"invalid token\", \"success\": false, \"data\": null }".getBytes());
        response.setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED);
        return response.writeWith(Mono.just(bodyDataBuffer));
    }

    private Mono<Void> goNext(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest req = exchange.getRequest();
        ServerHttpRequest request1 = req.mutate()
                .header("x-check-url", req.getURI().getPath())
                .build();
        return chain.filter(exchange.mutate().request(request1).build());
    }

    private boolean isIgnoreURI(String uri) {
        Set<String> URIs = config.getIgnoreUrls();
        return URIs.contains(uri);
    }

}
