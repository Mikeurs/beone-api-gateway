package com.beigene.beone.gateway.filter;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.util.JsonUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
public abstract class AbstractValidatorGatewayFilterFactory<T extends AbstractValidatorProperties> extends AbstractGatewayFilterFactory<T> {

    public static final String BEONE_VARIABLES_ATTRIBUTE = "BeOne.variables";

    @Getter
    protected T config;

    private final List<PathPattern> ignoreURIs = new ArrayList<>();

    public AbstractValidatorGatewayFilterFactory(Class<T> configClass) {
        super(configClass);
    }

    public AbstractValidatorGatewayFilterFactory(Class<T> configClass, T config) {
        super(configClass);
        setConfig(config);
    }

    public void setConfig(T config) {
        this.config = config;
        ignoreURIs.clear();
        ignoreURIs.addAll(buildIgnoreUriPatterns(config == null ? null : config.getIgnoreUrls()));
    }

    protected List<PathPattern> buildIgnoreUriPatterns(Set<String> uris) {
        if (uris == null || uris.isEmpty()) {
            return Collections.emptyList();
        }

        PathPatternParser parser = PathPatternParser.defaultInstance;
        return uris.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(parser::parse)
                .collect(Collectors.toList());
    }

    protected Mono<Void> goNext(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest req = exchange.getRequest();
        ServerHttpRequest request1 = req.mutate()
                .header("x-check-url", req.getURI().getPath())
                .build();
        return chain.filter(exchange.mutate().request(request1).build());
    }

    protected boolean isIgnoreURI(String uri) {
        return isIgnoreURI(uri, ignoreURIs);
    }

    protected boolean isIgnoreURI(String uri, List<PathPattern> patterns) {
        if (uri == null || patterns == null || patterns.isEmpty()) {
            return false;
        }
        return patterns.stream().anyMatch(s -> s.matches(PathContainer.parsePath(uri, PathContainer.Options.HTTP_PATH)));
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
        return exchange.getAttributeOrDefault(BEONE_VARIABLES_ATTRIBUTE, new HashMap<>());
    }

    public Object getBeOneVariable(ServerWebExchange exchange, String key) {
        return getBeOneVariables(exchange).get(key);
    }
}
