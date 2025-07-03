package com.beigene.beone.gateway.filter.docusign;

import com.beigene.beone.gateway.webclient.DocuSignWebClient;
import com.docusign.esign.model.EnvelopeDefinition;
import com.docusign.esign.model.EnvelopeSummary;
import com.docusign.esign.model.ViewUrl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

@Slf4j
@Component
public class ResponseMiddlewareFilter  implements GlobalFilter, Ordered {
    @Autowired
    private DocuSignWebClient docuSignWebClient;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/out/")) {
            return chain.filter(exchange);
        }

        if (path.endsWith("/envelopes")) {
            return createEnvelope(exchange, chain);
        }

        if (path.endsWith("/views/recipient")) {
            return getEnvelopeRecipientViewURL(exchange, chain);
        }

        if (path.endsWith("/identity_verification")) {
            return getIdentityVerification(exchange, chain);
        }

        // 构建目标 URL，提取 "/out/" 后的部分
        String targetPath = path.substring("/out".length()); // 获取 "/out/" 后面的路径
        String targetUrl = "https://demo.docusign.net" + targetPath; // 构建目标 API URL

        String token = (String) exchange.getAttribute("CustomAuthorization");

        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", token); // 添加 Authorization 标头
        headers.put("format", "json"); // 添加其他自定义标头
        headers.put("Accept", "application/json"); // 设置接受的内容类型
        headers.put("accountId", "84ba0449-1bc3-40eb-a7ee-45be135dff35");
        // 检查请求方法并处理
        if (exchange.getRequest().getMethod() == HttpMethod.POST) {
            // 处理 POST 请求
            return exchange.getRequest().getBody()
                    .collectList() // 收集请求体 DataBuffer
                    .flatMap(dataBuffers -> {
                        StringBuilder requestBodyBuilder = new StringBuilder();
                        for (DataBuffer dataBuffer : dataBuffers) {
                            byte[] bytes = new byte[dataBuffer.readableByteCount()];
                            dataBuffer.read(bytes);
                            requestBodyBuilder.append(new String(bytes, StandardCharsets.UTF_8));
                        }
                        String requestBody = requestBodyBuilder.toString();

                        try {
                            String filteredRequestBody = removeNullFields(requestBody);

                            // 关键修改点：直接返回 EnvelopeSummary 对象，由框架自动序列化
                            return docuSignWebClient.forwardRequest(targetUrl, filteredRequestBody, EnvelopeSummary.class, headers)
                                    .flatMap(envelopeSummary -> {
                                        ServerHttpResponse response = exchange.getResponse();
                                        response.setStatusCode(HttpStatus.OK);
                                        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

                                        try {
                                            return response.writeWith(Mono.just(response.bufferFactory().wrap(new ObjectMapper().writeValueAsString(envelopeSummary).getBytes(StandardCharsets.UTF_8))));
                                        } catch (JsonProcessingException e) {
                                            throw new RuntimeException(e);
                                        }
                                    });
                        } catch (IOException e) {
                            return Mono.error(new RuntimeException("请求体解析失败: " + e.getMessage()));
                        }
                    })
                    .onErrorResume(error -> {
                        log.error("请求转发失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else if (exchange.getRequest().getMethod() == HttpMethod.GET) {
            // 处理 GET 请求，使用 forwardGetRequest 方法
            return docuSignWebClient.forwardGetRequest(targetUrl, String.class, headers)
                    .flatMap(response -> {
                        // 将响应返回给客户端
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.OK);
                        responseToClient.getHeaders().setContentType(MediaType.APPLICATION_JSON); // 设置内容类型

                        DataBuffer bodyDataBuffer = responseToClient.bufferFactory().wrap(response.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(bodyDataBuffer));
                    })
                    .onErrorResume(error -> {
                        log.error("转发 GET 请求失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else {
            // 对于其他类型的请求，继续传递给下一个处理链
            return chain.filter(exchange);
        }
    }

    private Mono<Void> getIdentityVerification(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 构建目标 URL，提取 "/out/" 后的部分
        String targetPath = path.substring("/out".length()); // 获取 "/out/" 后面的路径
        String targetUrl = "https://demo.docusign.net" + targetPath; // 构建目标 API URL

        String token = (String) exchange.getAttribute("CustomAuthorization");

        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", token); // 添加 Authorization 标头
        headers.put("format", "json"); // 添加其他自定义标头
        headers.put("Accept", "application/json"); // 设置接受的内容类型
        headers.put("accountId", "84ba0449-1bc3-40eb-a7ee-45be135dff35");
        // 检查请求方法并处理
        if (exchange.getRequest().getMethod() == HttpMethod.POST) {
            // 处理 POST 请求
            return exchange.getRequest().getBody()
                    .collectList() // 收集请求体 DataBuffer
                    .flatMap(dataBuffers -> {
                        StringBuilder requestBodyBuilder = new StringBuilder();
                        for (DataBuffer dataBuffer : dataBuffers) {
                            byte[] bytes = new byte[dataBuffer.readableByteCount()];
                            dataBuffer.read(bytes);
                            requestBodyBuilder.append(new String(bytes, StandardCharsets.UTF_8));
                        }
                        String requestBody = requestBodyBuilder.toString();

                        try {
                            String filteredRequestBody = removeNullFields(requestBody);

                            // 关键修改点：直接返回 EnvelopeSummary 对象，由框架自动序列化
                            return docuSignWebClient.forwardRequest(targetUrl, filteredRequestBody, ViewUrl.class, headers)
                                    .flatMap(responseModel -> {
                                        ServerHttpResponse response = exchange.getResponse();
                                        response.setStatusCode(HttpStatus.OK);
                                        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

                                        try {
                                            return response.writeWith(Mono.just(response.bufferFactory().wrap(new ObjectMapper().writeValueAsString(responseModel).getBytes(StandardCharsets.UTF_8))));
                                        } catch (JsonProcessingException e) {
                                            throw new RuntimeException(e);
                                        }
                                    });
                        } catch (IOException e) {
                            return Mono.error(new RuntimeException("请求体解析失败: " + e.getMessage()));
                        }
                    })
                    .onErrorResume(error -> {
                        log.error("请求转发失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else if (exchange.getRequest().getMethod() == HttpMethod.GET) {
            // 处理 GET 请求，使用 forwardGetRequest 方法
            return docuSignWebClient.forwardGetRequest(targetUrl, String.class, headers)
                    .flatMap(response -> {
                        // 将响应返回给客户端
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.OK);
                        responseToClient.getHeaders().setContentType(MediaType.APPLICATION_JSON); // 设置内容类型

                        DataBuffer bodyDataBuffer = responseToClient.bufferFactory().wrap(response.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(bodyDataBuffer));
                    })
                    .onErrorResume(error -> {
                        log.error("转发 GET 请求失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else {
            // 对于其他类型的请求，继续传递给下一个处理链
            return chain.filter(exchange);
        }
    }


    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER + 2;
    }

    private Mono<Void> getEnvelopeRecipientViewURL(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 构建目标 URL，提取 "/out/" 后的部分
        String targetPath = path.substring("/out".length()); // 获取 "/out/" 后面的路径
        String targetUrl = "https://demo.docusign.net" + targetPath; // 构建目标 API URL

        String token = (String) exchange.getAttribute("CustomAuthorization");

        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", token); // 添加 Authorization 标头
        headers.put("format", "json"); // 添加其他自定义标头
        headers.put("Accept", "application/json"); // 设置接受的内容类型
        headers.put("accountId", "84ba0449-1bc3-40eb-a7ee-45be135dff35");
        // 检查请求方法并处理
        if (exchange.getRequest().getMethod() == HttpMethod.POST) {
            // 处理 POST 请求
            return exchange.getRequest().getBody()
                    .collectList() // 收集请求体 DataBuffer
                    .flatMap(dataBuffers -> {
                        StringBuilder requestBodyBuilder = new StringBuilder();
                        for (DataBuffer dataBuffer : dataBuffers) {
                            byte[] bytes = new byte[dataBuffer.readableByteCount()];
                            dataBuffer.read(bytes);
                            requestBodyBuilder.append(new String(bytes, StandardCharsets.UTF_8));
                        }
                        String requestBody = requestBodyBuilder.toString();

                        try {
                            String filteredRequestBody = removeNullFields(requestBody);

                            // 关键修改点：直接返回 EnvelopeSummary 对象，由框架自动序列化
                            return docuSignWebClient.forwardRequest(targetUrl, filteredRequestBody, String.class, headers)
                                    .flatMap(responseModel -> {
                                        ServerHttpResponse response = exchange.getResponse();
                                        response.setStatusCode(HttpStatus.OK);
                                        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

                                        try {
                                            return response.writeWith(Mono.just(response.bufferFactory().wrap(new ObjectMapper().writeValueAsString(responseModel).getBytes(StandardCharsets.UTF_8))));
                                        } catch (JsonProcessingException e) {
                                            throw new RuntimeException(e);
                                        }
                                    });
                        } catch (IOException e) {
                            return Mono.error(new RuntimeException("请求体解析失败: " + e.getMessage()));
                        }
                    })
                    .onErrorResume(error -> {
                        log.error("请求转发失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else if (exchange.getRequest().getMethod() == HttpMethod.GET) {
            // 处理 GET 请求，使用 forwardGetRequest 方法
            return docuSignWebClient.forwardGetRequest(targetUrl, String.class, headers)
                    .flatMap(response -> {
                        // 将响应返回给客户端
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.OK);
                        responseToClient.getHeaders().setContentType(MediaType.APPLICATION_JSON); // 设置内容类型

                        DataBuffer bodyDataBuffer = responseToClient.bufferFactory().wrap(response.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(bodyDataBuffer));
                    })
                    .onErrorResume(error -> {
                        log.error("转发 GET 请求失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else {
            // 对于其他类型的请求，继续传递给下一个处理链
            return chain.filter(exchange);
        }
    }

    private Mono<Void> createEnvelope(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 构建目标 URL，提取 "/out/" 后的部分
        String targetPath = path.substring("/out".length()); // 获取 "/out/" 后面的路径
        String targetUrl = "https://demo.docusign.net/restapi" + targetPath; // 构建目标 API URL

        String token = (String) exchange.getAttribute("CustomAuthorization");

        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", token); // 添加 Authorization 标头
        headers.put("format", "json"); // 添加其他自定义标头
        headers.put("Accept", "application/json"); // 设置接受的内容类型
        headers.put("accountId", "84ba0449-1bc3-40eb-a7ee-45be135dff35");
        // 检查请求方法并处理
        if (exchange.getRequest().getMethod() == HttpMethod.POST) {
            // 处理 POST 请求
            return exchange.getRequest().getBody()
                    .collectList() // 收集请求体 DataBuffer
                    .flatMap(dataBuffers -> {
                        StringBuilder requestBodyBuilder = new StringBuilder();
                        for (DataBuffer dataBuffer : dataBuffers) {
                            byte[] bytes = new byte[dataBuffer.readableByteCount()];
                            dataBuffer.read(bytes);
                            requestBodyBuilder.append(new String(bytes, StandardCharsets.UTF_8));
                        }
                        String requestBody = requestBodyBuilder.toString();

                        try {
                            String filteredRequestBody = removeNullFields(requestBody);

                            // 关键修改点：直接返回 EnvelopeSummary 对象，由框架自动序列化
                            return docuSignWebClient.forwardRequest(targetUrl, filteredRequestBody, String.class, headers)
                                    .flatMap(envelopeSummary -> {
                                        ServerHttpResponse response = exchange.getResponse();
                                        response.setStatusCode(HttpStatus.OK);
                                        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

                                        try {
                                            return response.writeWith(Mono.just(response.bufferFactory().wrap(new ObjectMapper().writeValueAsString(envelopeSummary).getBytes(StandardCharsets.UTF_8))));
                                        } catch (JsonProcessingException e) {
                                            throw new RuntimeException(e);
                                        }
                                    });
                        } catch (IOException e) {
                            return Mono.error(new RuntimeException("请求体解析失败: " + e.getMessage()));
                        }
                    })
                    .onErrorResume(error -> {
                        log.error("请求转发失败: {}", error.getMessage());
                        ServerHttpResponse responseToClient = exchange.getResponse();
                        responseToClient.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        String errorResponse = "{\"error\": \"转发请求失败: " + error.getMessage() + "\"}";
                        DataBuffer errorBodyDataBuffer = responseToClient.bufferFactory().wrap(errorResponse.getBytes(StandardCharsets.UTF_8));
                        return responseToClient.writeWith(Mono.just(errorBodyDataBuffer));
                    });
        } else {
            // 对于其他类型的请求，继续传递给下一个处理链
            return chain.filter(exchange);
        }
    }

    private String removeNullFields(String jsonString) throws IOException {
        ObjectMapper objectMapper = new ObjectMapper();

        // 解析 JSON 到 JsonNode
        JsonNode rootNode = objectMapper.readTree(jsonString);

        // 处理并移除 Null 字段
        removeNullFieldsRecursively(rootNode);

        // 将处理后的 JsonNode 序列化回 JSON 字符串
        return objectMapper.writeValueAsString(rootNode);
    }

    /**
     * 递归移除 JSON Node 中的 Null 字段
     * @param node
     */
    private void removeNullFieldsRecursively(JsonNode node) {
        if (node.isObject()) {
            ObjectNode objectNode = (ObjectNode) node;
            Iterator<String> fieldNames = objectNode.fieldNames();
            while (fieldNames.hasNext()) {
                String fieldName = fieldNames.next();
                JsonNode childNode = objectNode.get(fieldName);
                if (childNode.isNull()) {
                    fieldNames.remove();
                } else {
                    removeNullFieldsRecursively(childNode);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode arrayItem : node) {
                removeNullFieldsRecursively(arrayItem);
            }
        }
    }
}
