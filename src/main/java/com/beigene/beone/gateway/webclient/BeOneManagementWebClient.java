package com.beigene.beone.gateway.webclient;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.beigene.beone.gateway.util.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.UnsupportedMediaTypeException;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class BeOneManagementWebClient {

    private static final Duration USER_INFO_CACHE_TTL = Duration.ofHours(12);
    private static final Duration GROUPS_CACHE_TTL = Duration.ofHours(12);

    private final WebClient webClient;
    private final ConcurrentHashMap<String, CacheEntry<ApiResult<List<GroupResponse>>>> groupsCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CacheEntry<ApiResult<UserResponse>>> userInfoCache = new ConcurrentHashMap<>();
    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    public BeOneManagementWebClient(WebClientFactory webClientFactory) {
        // 使用工厂创建指向"beone-management"服务的WebClient
        this.webClient = webClientFactory.createWebClient("beone-management");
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
        String cacheKey = resolveUserCacheKey(user);
        ApiResult<List<GroupResponse>> cached = getIfPresent(groupsCache, cacheKey);
        if (cached != null) {
            return Mono.just(cached);
        }

        return webClient.post()
                .uri("/me/groups")
                .header(Constants.HEADER_USER, user)
                .retrieve()
                .bodyToMono(new org.springframework.core.ParameterizedTypeReference<ApiResult<List<GroupResponse>>>() {})
                .doOnNext(result -> {
                    if (isCacheableResult(result)) {
                        putCache(groupsCache, cacheKey, result, GROUPS_CACHE_TTL);
                    }
                });
    }

    public Mono<ApiResult<UserResponse>> userAsync(String user) {
        String cacheKey = resolveUserCacheKey(user);
        ApiResult<UserResponse> cached = getIfPresent(userInfoCache, cacheKey);
        if (cached != null) {
            return Mono.just(cached);
        }

        return webClient.post()
                .uri("/me/info")
                .header(Constants.HEADER_USER, user)
                .retrieve()
                .bodyToMono(new org.springframework.core.ParameterizedTypeReference<ApiResult<UserResponse>>() {})
                .doOnNext(result -> {
                    if (isCacheableResult(result)) {
                        putCache(userInfoCache, cacheKey, result, USER_INFO_CACHE_TTL);
                    }
                });
    }

    private String resolveUserCacheKey(String user) {
        if (user == null || user.isBlank()) {
            return null;
        }
        try {
            JsonNode root = JsonUtil.getObjectMapper().readTree(user);
            JsonNode userIdNode = root.get("userId");
            if (userIdNode != null && !userIdNode.asText().isBlank()) {
                return "uid:" + userIdNode.asText();
            }
        } catch (Exception ignored) {
            // Fallback to raw payload as cache key when parsing fails.
        }
        return "raw:" + user;
    }

    private <T> ApiResult<T> getIfPresent(ConcurrentHashMap<String, CacheEntry<ApiResult<T>>> cache, String key) {
        if (key == null || key.isBlank()) {
            return null;
        }

        CacheEntry<ApiResult<T>> entry = cache.get(key);
        if (entry == null) {
            return null;
        }

        if (entry.expiresAt().isBefore(Instant.now())) {
            cache.remove(key, entry);
            return null;
        }

        return entry.value();
    }

    private <T> void putCache(ConcurrentHashMap<String, CacheEntry<ApiResult<T>>> cache,
                              String key,
                              ApiResult<T> value,
                              Duration ttl) {
        if (key == null || key.isBlank() || value == null) {
            return;
        }
        cache.put(key, new CacheEntry<>(value, Instant.now().plus(ttl)));
    }

    private boolean isCacheableResult(ApiResult<?> result) {
        return result != null && ApiResult.OK.equalsIgnoreCase(result.getCode());
    }

    private record CacheEntry<T>(T value, Instant expiresAt) {
    }
}