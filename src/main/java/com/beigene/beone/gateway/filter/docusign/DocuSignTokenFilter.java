package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.util.JsonUtil;
import com.beigene.beone.gateway.webclient.DocuSignWebClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class DocuSignTokenFilter implements GlobalFilter, Ordered {
    @Autowired
    private DocuSignWebClient docuSignWebClient;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/out/")) {
            return chain.filter(exchange);
        }

        return docuSignWebClient.getOAuthToken()
                .flatMap(token -> {
                    log.info("##DocuSignTokenFilter## 获取到 DocuSign 访问令牌: {}", token);

                    // 创建 ApiResult 对象
                    ApiResult<String> apiResult = ApiResult.Success(token);

                    // 序列化 ApiResult 对象
                    DataBuffer bodyDataBuffer = exchange.getResponse().bufferFactory().wrap(JsonUtil.serialize(apiResult).getBytes(StandardCharsets.UTF_8));

                    // 设置响应状态和内容类型
                    ServerHttpResponse response = exchange.getResponse();
                    response.setStatusCode(HttpStatus.OK);
                    response.getHeaders().add("Content-Type", "application/json");

                    return response.writeWith(Mono.just(bodyDataBuffer));
                })
                .onErrorResume(error -> {
                    log.error("##DocuSignTokenFilter## 获取 DocuSign 访问令牌失败: {}", error.getMessage());

                    // 创建 ApiResult 对象以返回错误信息
                    ApiResult<Object> apiResult = ApiResult.builder()
                            .code(ResultCodeEnum.OUTBOUND_REQUEST_TOKEN_GET_FAILED.getCode()) //
                            .message("获取 Token 失败: " + error.getMessage())
                            .data(null) // 没有数据返回
                            .build();

                    // 序列化 ApiResult 对象
                    DataBuffer bodyDataBuffer = exchange.getResponse().bufferFactory().wrap(JsonUtil.serialize(apiResult).getBytes(StandardCharsets.UTF_8));

                    // 设置响应状态和内容类型
                    ServerHttpResponse response = exchange.getResponse();
                    response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                    response.getHeaders().add("Content-Type", "application/json");

                    return response.writeWith(Mono.just(bodyDataBuffer));
                });
    }

    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER + 2;
    }




}
