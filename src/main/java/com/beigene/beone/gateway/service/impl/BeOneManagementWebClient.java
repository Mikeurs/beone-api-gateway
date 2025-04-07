package com.beigene.beone.gateway.service.impl;
import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
import com.beigene.beone.gateway.facade.GroupResponse;
import com.beigene.beone.gateway.facade.ResourceResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.UnsupportedMediaTypeException;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;

@Service
public class BeOneManagementWebClient {

    private final WebClient webClient;

    @Autowired
    public BeOneManagementWebClient(WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<ApiResult<List<ResourceResponse>>> getPermissions(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/{applicationId}/permission", applicationId)
                .header("Content-Type", "application/json")
                .header("Accept", "text/json") // 显式设置 Accept 头
                .bodyValue(userJson)
                .retrieve()
                .onStatus(httpStatus -> httpStatus.is4xxClientError() || httpStatus.is5xxServerError(),
                        clientResponse -> Mono.error(new RuntimeException("HTTP error: " + clientResponse.statusCode())))
                .bodyToMono(new ParameterizedTypeReference<ApiResult<List<ResourceResponse>>>() {})
                .onErrorResume(UnsupportedMediaTypeException.class, ex -> {
                   //log.error("Unsupported media type: {}", ex.getMessage());
                    // 可以在这里进行错误处理或转换
                    return Mono.just(new ApiResult<>()); // 返回默认或空的结果
                });
    }

    public Mono<ApiResult<List<GroupResponse>>> groupsAsync(String user) {
        return webClient.post()
                .uri("/me/groups")
                .header(Constants.HEADER_USER, user)
                .retrieve()
                .bodyToMono(new org.springframework.core.ParameterizedTypeReference<ApiResult<List<GroupResponse>>>() {});
    }

    public Mono<String> getPermissions2(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/{applicationId}/permission2", applicationId)
                .header("Content-Type", "application/json")
                .header("Accept", "text/json") // 显式设置 Accept 头
                .bodyValue(userJson)
                .retrieve()
                .onStatus(httpStatus -> httpStatus.is4xxClientError() || httpStatus.is5xxServerError(),
                        clientResponse -> Mono.error(new RuntimeException("HTTP error: " + clientResponse.statusCode())))
                .bodyToMono(new ParameterizedTypeReference<String>() {})
                .onErrorResume(UnsupportedMediaTypeException.class, ex -> {
                    //log.error("Unsupported media type: {}", ex.getMessage());
                    // 可以在这里进行错误处理或转换
                    return Mono.just("failed"); // 返回默认或空的结果
                });
    }

    public Mono<String> getPermissions3(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/permission3")
                .header("Content-Type", "application/json")
                .header("Accept", "text/json") // 显式设置 Accept 头
                .bodyValue(userJson)
                .retrieve()
                .onStatus(httpStatus -> httpStatus.is4xxClientError() || httpStatus.is5xxServerError(),
                        clientResponse -> Mono.error(new RuntimeException("HTTP error: " + clientResponse.statusCode())))
                .bodyToMono(new ParameterizedTypeReference<String>() {})
                .onErrorResume(UnsupportedMediaTypeException.class, ex -> {
                    //log.error("Unsupported media type: {}", ex.getMessage());
                    // 可以在这里进行错误处理或转换
                    return Mono.just("failed"); // 返回默认或空的结果
                });
    }
}