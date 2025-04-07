package com.beigene.beone.gateway.filter.token;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.constant.Constants;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.facade.BeOneManagementFacade;
import com.beigene.beone.gateway.facade.GroupResponse;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipal;
import com.beigene.beone.gateway.filter.token.aad.UserPrincipalManager;
import com.beigene.beone.gateway.util.JsonUtil;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.proc.BadJWTException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import reactor.core.publisher.Mono;

import java.text.ParseException;
import java.util.*;

import lombok.extern.slf4j.Slf4j;

import static com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory.BEONE_VARIABLES_ATTRIBUTE;

@Slf4j
@Component
public class GlobalTokenValidatorFilter  implements GlobalFilter, Ordered {

    private final List<PathPattern> ignoreURIs = new ArrayList<>();

    @Autowired
    private UserPrincipalManager principalManager;

    private BeOneManagementFacade beOneManagementFacade;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var id = exchange.getRequest().getId();
        String targetUriPath = exchange.getRequest().getURI().getPath();
        log.info("##TokenValidatorGatewayFilterFactory## receive request, uri = {}", targetUriPath);
        if (true){//(isIgnoreURI(targetUriPath)) {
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
            ApiResult<List<GroupResponse>> groupsAsync = beOneManagementFacade.GroupsAsync(JsonUtil.serialize(user));
            if (groupsAsync.getCode().equalsIgnoreCase(ApiResult.OK)) {
                List<GroupResponse> groupResponses = groupsAsync.getData();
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
            Map<String, Object> attributes = userPrincipal.getClaims();
            attributes.put(com.beigene.beone.framework.constant.model.Constants.HEADER_USER, user);
            putBeOneVariables(exchange, attributes);
            log.info("##TokenValidatorGatewayFilterFactory## token is valid, go next.");
            return chain.filter(exchange.mutate().request(request).build());

        } catch (BadJWTException ex) {
            log.error("##TokenValidatorGatewayFilterFactory## token BadJWTException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
            // Invalid JWT. Either expired or not yet valid.
            return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
        } catch (ParseException | BadJOSEException | JOSEException ex) {
            log.error("##TokenValidatorGatewayFilterFactory## token ParseException, token={}, targetUriPath= {}", aadIssuedBearerToken, targetUriPath, ex);
            return responseInvalidRequest(exchange, ResultCodeEnum.UNAUTHORIZED);
        }
    }

    protected Mono<Void> goNext(ServerWebExchange exchange, GatewayFilterChain chain) {
        /*ServerHttpRequest req = exchange.getRequest();
        ServerHttpRequest request1 = req.mutate()
                .header("x-check-url", req.getURI().getPath())
                .build();
        return chain.filter(exchange.mutate().request(request1).build());*/
        return chain.filter(exchange);
    }

    protected boolean isIgnoreURI(String uri) {
        return ignoreURIs.stream().anyMatch(s -> s.matches(PathContainer.parsePath(uri, PathContainer.Options.HTTP_PATH)));
    }

    protected Mono<Void> responseInvalidRequest(ServerWebExchange exchange, ResultCodeEnum resultCode) {
        log.info("## responseInvalidRequest");
        ServerHttpResponse response = exchange.getResponse();
        ApiResult<Object> apiResult = ApiResult.builder().code(resultCode.getCode()).message(resultCode.getMessage()).data(null).build();
        DataBuffer bodyDataBuffer = response.bufferFactory().wrap(JsonUtil.serialize(apiResult).getBytes());
        response.setStatusCode(HttpStatus.OK);
        return response.writeWith(Mono.just(bodyDataBuffer));
    }

    public void putBeOneVariables(ServerWebExchange exchange, Map<String, Object> variables) {
        if (exchange.getAttributes().containsKey(BEONE_VARIABLES_ATTRIBUTE)) {
            Map<String, Object> existingVariables = (Map<String, Object>) exchange.getAttributes()
                    .get(BEONE_VARIABLES_ATTRIBUTE);
            HashMap<String, Object> newVariables = new HashMap<>();
            newVariables.putAll(existingVariables);
            newVariables.putAll(variables);
            exchange.getAttributes().put(BEONE_VARIABLES_ATTRIBUTE, newVariables);
        }
        else {
            exchange.getAttributes().put(BEONE_VARIABLES_ATTRIBUTE, variables);
        }
    }

    public void putBeOneVariable(ServerWebExchange exchange, String key, Object value) {
        Map<String, Object> variables = new HashMap<>();
        variables.put(key, value);
        putBeOneVariables(exchange, variables);
    }

    public Map<String, String> getBeOneVariables(ServerWebExchange exchange) {
        var a = exchange.getAttributeOrDefault("USER-SPEC", new HashMap<>());
        return exchange.getAttributeOrDefault(BEONE_VARIABLES_ATTRIBUTE, new HashMap<>());
    }

    public Object getBeOneVariable(ServerWebExchange exchange, String key) {
        return getBeOneVariables(exchange).get(key);
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
