package com.beigene.beone.gateway.filter.permission;

import com.beigene.beone.gateway.webclient.ResourceResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

/**
 * In-memory sliding TTL cache for flat permission resources keyed by application + userId.
 */
@Slf4j
@Component
public class FlatResourcePermissionCache {

    @Data
    @AllArgsConstructor
    private static class Entry {
        private List<ResourceResponse> resources;
        private long expireAt;       // epoch millis
        private volatile long lastAccess; // epoch millis
    }

    private final ConcurrentMap<String, Entry> store = new ConcurrentHashMap<>();
    private final int ttlSeconds;      // 统一TTL
    private final int maxEntries;      // 最大条目

    public FlatResourcePermissionCache(PermissionValidatorProperties properties) {
        this.ttlSeconds = properties.getFlatCacheTtlSeconds();
        this.maxEntries = properties.getFlatCacheMaxEntries();
    }

    // 备用构造（测试用）
//    FlatResourcePermissionCache(int ttlSeconds, int maxEntries) {
//        this.ttlSeconds = ttlSeconds;
//        this.maxEntries = maxEntries;
//    }

    /**
     * Get cached resources if not expired; apply sliding expiration if accessed late in window.
     */
    public List<ResourceResponse> get(String key) {
        Entry e = store.get(key);
        if (e == null) return null;
        long now = Instant.now().toEpochMilli();
        if (now >= e.getExpireAt()) {
            store.remove(key);
            return null;
        }
        long window = ttlSeconds * 1000L;
        if (e.getExpireAt() - now < window / 2) { // 滑动续命
            e.setExpireAt(now + window);
        }
        e.setLastAccess(now);
        return e.getResources();
    }

    public void put(String key, List<ResourceResponse> resources) {
        long now = Instant.now().toEpochMilli();
        long expireAt = now + ttlSeconds * 1000L;
        store.put(key, new Entry(resources, expireAt, now));
        evictIfNeeded();
    }

    public void invalidate(String key) {
        store.remove(key);
    }

    public int size() { return store.size(); }

    /** Evict least-recently-accessed entries if size exceeds maxEntries */
    private void evictIfNeeded() {
        int current = store.size();
        if (current <= maxEntries) return;
        int removeCount = current - maxEntries;
        List<Map.Entry<String, Entry>> toRemove = store.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().getLastAccess()))
                .limit(removeCount)
                .collect(Collectors.toList());
        for (Map.Entry<String, Entry> entry : toRemove) {
            store.remove(entry.getKey());
        }
        log.info("FlatResourcePermissionCache evicted {} entries", removeCount);
    }

    /** Scheduled cleanup hook (optional external trigger) */
    public void cleanupExpired() {
        long now = Instant.now().toEpochMilli();
        int removed = 0;
        for (Map.Entry<String, Entry> entry : store.entrySet()) {
            if (now >= entry.getValue().getExpireAt()) {
                if (store.remove(entry.getKey()) != null) removed++;
            }
        }
        if (removed > 0) {
            log.info("FlatResourcePermissionCache cleanup removed {} expired entries", removed);
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void scheduledCleanup() {
        cleanupExpired();
    }
}
