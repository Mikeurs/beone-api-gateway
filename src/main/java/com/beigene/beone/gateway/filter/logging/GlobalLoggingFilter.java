package com.beigene.beone.gateway.filter.logging;

import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Date;
import java.util.HashMap;

@Slf4j
@Component
public class GlobalLoggingFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startTime = System.currentTimeMillis();
        return chain.filter(exchange)
                .then(Mono.fromRunnable(() -> {
                    long endTime = System.currentTimeMillis();
                    String path = exchange.getRequest().getURI().getPath();
                    String hostAddress = exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
                    HashMap<Object, Object> claims = exchange.getAttributeOrDefault(AbstractValidatorGatewayFilterFactory.BEONE_VARIABLES_ATTRIBUTE, new HashMap<>());
                    log.info("##GlobalLoggingFilter## path = {}, hostAddress = {}, claims = {}, startTime = {}, finishTime = {}, cost = {}ms",
                            path, hostAddress, claims, new Date(startTime), new Date(endTime), endTime - startTime);
                }));
    }

    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER + 1;
    }
}
