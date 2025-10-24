package com.beigene.beone.gateway.webclient;
import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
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

    public Mono<ApiResult<List<ResourceResponse>>> getActionsFlat(String applicationId, String userJson) {
        return webClient.post()
                .uri("/me/{applicationId}/actions/flat", applicationId)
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

    public Mono<ApiResult<UserResponse>> userAsync(String user) {
        return webClient.post()
                .uri("/me/info")
                .header(Constants.HEADER_USER, user)
                .retrieve()
                .bodyToMono(new org.springframework.core.ParameterizedTypeReference<ApiResult<UserResponse>>() {});
    }
}