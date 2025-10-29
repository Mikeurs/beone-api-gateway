package com.beigene.beone.gateway.webclient;
import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.UnsupportedMediaTypeException;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.util.List;

@Service
public class BeOneManagementWebClient {

    private final WebClient webClient;
    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    public BeOneManagementWebClient(WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<ApiResult<List<ResourceResponse>>> getPermissions(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/{applicationId}/permission", applicationId)
                .header("USER-SPEC", userJson)
                .retrieve()
                .onStatus(httpStatus -> httpStatus.is4xxClientError() || httpStatus.is5xxServerError(),
                        clientResponse -> Mono.error(new RuntimeException("HTTP error: " + clientResponse.statusCode())))
                .bodyToMono(String.class)
                .flatMap(jsonString -> {
                    try {
                        ApiResult<List<ResourceResponse>> result = objectMapper.readValue(jsonString, new TypeReference<ApiResult<List<ResourceResponse>>>() {});
                        return Mono.just(result);
                    } catch (IOException e) {
                        return Mono.error(e);
                    }
                })
                .onErrorResume(UnsupportedMediaTypeException.class, ex -> {
                   //log.error("Unsupported media type: {}", ex.getMessage());
                    // 可以在这里进行错误处理或转换
                    return Mono.just(new ApiResult<>()); // 返回默认或空的结果
                })
                .onErrorResume(Throwable.class, ex -> {
                    //log.error("Error occurred while fetching permissions: {}", ex.getMessage());
                    return Mono.just(new ApiResult<>()); // 返回默认或空的结果
                });
    }

    public Mono<ApiResult<List<ResourceResponse>>> getActionsFlat(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/{applicationId}/actions/flat", applicationId)
                .header("USER-SPEC", userJson)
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

    public Mono<ApiResult<UserResponse>> userAsync(String user) {
        return webClient.post()
                .uri("/me/info")
                .header(Constants.HEADER_USER, user)
                .retrieve()
                .bodyToMono(new org.springframework.core.ParameterizedTypeReference<ApiResult<UserResponse>>() {});
    }
}