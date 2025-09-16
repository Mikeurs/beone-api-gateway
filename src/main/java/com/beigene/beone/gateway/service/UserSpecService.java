package com.beigene.beone.gateway.service;

import com.beigene.beone.gateway.model.OptimizedUser;
import com.beigene.beone.gateway.util.JsonUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Service for handling user data encoding for downstream transmission
 * API Gateway only needs encoding functionality
 */
@Slf4j
@Service
public class UserSpecService {

    /**
     * Convert OptimizedUser to Base64 encoded JSON string for X-User-Spec header
     *
     * @param user OptimizedUser object
     * @return Base64 encoded JSON string
     */
    public String encodeUserSpec(OptimizedUser user) {
        try {
            if (user == null) {
                return "";
            }

            String jsonString = JsonUtil.serialize(user);
            byte[] jsonBytes = jsonString.getBytes(StandardCharsets.UTF_8);
            String base64String = Base64.getEncoder().encodeToString(jsonBytes);

            log.debug("Encoded user spec: {} characters", base64String.length());
            return base64String;
        } catch (Exception e) {
            log.error("Failed to encode user spec", e);
            return "";
        }
    }

    /**
     * Validate that the Base64 string is not too large for HTTP headers
     *
     * @param base64String Base64 encoded string
     * @return true if size is acceptable, false if too large
     */
    public boolean validateHeaderSize(String base64String) {
        if (base64String == null) {
            return true;
        }

        // Most HTTP servers have header size limits around 8KB-16KB
        // We'll use a conservative limit of 6KB for the user spec header
        final int MAX_HEADER_SIZE = 10 * 1024; // 6KB

        boolean isValid = base64String.length() <= MAX_HEADER_SIZE;
        if (!isValid) {
            log.warn("User spec header size ({} bytes) exceeds maximum limit ({} bytes)",
                    base64String.length(), MAX_HEADER_SIZE);
        }

        return isValid;
    }
}

