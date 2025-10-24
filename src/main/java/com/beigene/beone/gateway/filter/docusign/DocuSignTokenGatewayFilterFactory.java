package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.filter.permission.PermissionValidatorProperties;
import com.beigene.beone.gateway.util.JsonUtil;
import com.beigene.beone.gateway.webclient.BeOneManagementWebClient;
import com.beigene.beone.gateway.webclient.DocuSignWebClient;
import com.fasterxml.jackson.core.JsonProcessingException;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class DocuSignTokenGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<DocuSignTokenProperties> {
    private final DocuSignWebClient docuSignWebClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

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
                        String customAuthorization = "Bearer " + accessToken;
                        // 1. 构建目标URL
                        String originalPath = exchange.getRequest().getURI().getPath();
                        String targetPath = originalPath.replaceFirst("^/out", ""); // 移除/out前缀
                        String targetUrl = "https://demo.docusign.net" + targetPath;

                        // 2. 获取请求方法
                        HttpMethod method = exchange.getRequest().getMethod();
                        HttpHeaders headers = exchange.getRequest().getHeaders();
                        // 3. 根据请求方法处理
                        if (method == HttpMethod.POST) {
                            return handlePostRequest(exchange, targetUrl, customAuthorization, headers);
                        } else if (method == HttpMethod.GET) {
                            return handleGetRequest(exchange, targetUrl, customAuthorization, headers);
                        } else {
                            return sendErrorResponse(exchange, "Unsupported HTTP method: " + method);
                        }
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

    private Mono<Void> handlePostRequest(ServerWebExchange exchange, String targetUrl, String token, HttpHeaders headers) {
        // 获取原始请求头（排除敏感头）
        /*exchange.getRequest().getHeaders().entrySet().stream()
                .filter(entry -> !entry.getKey().equalsIgnoreCase("authorization"))
                .forEach(entry -> headers.addAll(entry.getKey(), entry.getValue()));*/

        return docuSignWebClient.forwardRequest(
                targetUrl,
                "",
                headers,
                token,
                exchange.getRequest().getBody()
        ).flatMap(response -> buildResponse(exchange, response))
        .onErrorResume(e -> handleError(exchange, e));
        /*return exchange.getRequest().getBody()
                .collectList()
                .flatMap(dataBuffers -> {
                    // 拼接请求体
                    StringBuilder bodyBuilder = new StringBuilder();
                    dataBuffers.forEach(buffer -> {
                        byte[] bytes = new byte[buffer.readableByteCount()];
                        buffer.read(bytes);
                        bodyBuilder.append(new String(bytes, StandardCharsets.UTF_8));
                    });

                    // 转发请求
                    return docuSignWebClient.forwardRequest(
                            targetUrl,
                            bodyBuilder.toString(),
                            headers,
                            token,
                            exchange.getRequest().getBody()
                    ).flatMap(response -> buildResponse(exchange, response));
                })
                .onErrorResume(e -> handleError(exchange, e));*/
    }

    private Mono<Void> handleGetRequest(ServerWebExchange exchange, String targetUrl, String token, HttpHeaders headers) {
        // 获取原始请求头（排除敏感头）
        /*HttpHeaders headers = new HttpHeaders();
        exchange.getRequest().getHeaders().entrySet().stream()
                .filter(entry -> !entry.getKey().equalsIgnoreCase("authorization"))
                .forEach(entry -> headers.addAll(entry.getKey(), entry.getValue()));*/

        return docuSignWebClient.forwardGetRequest(
                        targetUrl,
                        headers,
                        token
                ).flatMap(response -> buildResponse(exchange, response))
                .onErrorResume(e -> handleError(exchange, e));
    }

    private Mono<Void> buildResponse(ServerWebExchange exchange, Object response) {
        ServerHttpResponse serverResponse = exchange.getResponse();
        serverResponse.setStatusCode(HttpStatus.OK);

        try {
            byte[] responseBytes;
            if (response instanceof byte[]) {
                // 处理二进制响应（如PDF）
                responseBytes = (byte[]) response;
                serverResponse.getHeaders().setContentType(MediaType.APPLICATION_PDF);
            } else {
                // 处理JSON响应
                responseBytes = objectMapper.writeValueAsString(response).getBytes(StandardCharsets.UTF_8);
                serverResponse.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            }

            DataBuffer buffer = serverResponse.bufferFactory().wrap(responseBytes);
            return serverResponse.writeWith(Mono.just(buffer));
        } catch (JsonProcessingException e) {
            return sendErrorResponse(exchange, "Response serialization failed: " + e.getMessage());
        }
    }

    private Mono<Void> handleError(ServerWebExchange exchange, Throwable e) {
        log.error("请求转发失败: {}", e.getMessage());
        return sendErrorResponse(exchange, "Request forwarding failed: " + e.getMessage());
    }

    private Mono<Void> sendErrorResponse(ServerWebExchange exchange, String errorMsg) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        ApiResult<Object> errorResult = ApiResult.builder()
                .code(ResultCodeEnum.BAD_REQUEST.getCode())
                .message(errorMsg)
                .data(null)
                .build();

        try {
            DataBuffer buffer = response.bufferFactory().wrap(
                    objectMapper.writeValueAsString(errorResult).getBytes(StandardCharsets.UTF_8)
            );
            return response.writeWith(Mono.just(buffer));
        } catch (JsonProcessingException e) {
            return response.setComplete(); // 如果连错误信息都无法序列化，直接返回空响应
        }
    }

}
