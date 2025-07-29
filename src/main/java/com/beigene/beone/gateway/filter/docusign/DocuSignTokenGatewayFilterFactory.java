package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.filter.permission.PermissionValidatorProperties;
import com.beigene.beone.gateway.util.JsonUtil;
import com.beigene.beone.gateway.webclient.BeOneManagementWebClient;
import com.beigene.beone.gateway.webclient.DocuSignWebClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class DocuSignTokenGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<DocuSignTokenProperties> {
    private final DocuSignWebClient docuSignWebClient;

    public DocuSignTokenGatewayFilterFactory(DocuSignTokenProperties config, DocuSignWebClient docuSignWebClient) {
        super(DocuSignTokenProperties.class, config);
        this.docuSignWebClient = docuSignWebClient;
    }

    @Override
    public GatewayFilter apply(DocuSignTokenProperties config) {
        return (exchange, chain) -> {
            String path = exchange.getRequest().getURI().getPath();
            /*if (!path.startsWith("/out/")) {
                return chain.filter(exchange);
            }*/

            return docuSignWebClient.getOAuthToken()
                    .flatMap(token -> {
                        String accessToken = extractAccessToken(token); // 提取 token

                        log.info("##DocuSignTokenFilter## 获取到 DocuSign 访问令牌: {}", token);

                        // 设置响应状态和内容类型
                        exchange.getAttributes().put("CustomAuthorization", "Bearer " + accessToken);

                        return chain.filter(exchange);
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
        };
    }

    // 提取 access_token 的方法
    private String extractAccessToken(String jsonResponse) {
        try {
            // 使用 ObjectMapper 来解析 JSON
            ObjectMapper objectMapper = new ObjectMapper();
            JsonNode jsonNode = objectMapper.readTree(jsonResponse);
            return jsonNode.get("access_token").asText(); // 读取 access_token 的值
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 响应失败: " + e.getMessage(), e);
        }
    }


}
