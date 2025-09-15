package com.beigene.beone.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.Builder;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.Set;

/**
 * Optimized user model for downstream transmission
 * Contains user information and country access control data
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OptimizedUser {

    /**
     * User unique identifier
     */
    @JsonProperty("userId")
    private Object userId;

    /**
     * User display name
     */
    @JsonProperty("displayName")
    private String displayName;

    /**
     * User email address
     */
    @JsonProperty("mail")
    private String mail;

    /**
     * User group IDs
     */
    @JsonProperty("groupIds")
    private Set<Object> groupIds;

    /**
     * Country codes related to user's access control
     * The meaning depends on accessMode:
     * - "restricted"/"allowed": countries user can access
     * - "user_only"/"none": user's own country
     * - "empty": empty set
     */
    @JsonProperty("countries")
    private Set<String> countries;

    /**
     * User's home country (from usageLocation)
     */
    @JsonProperty("userCountry")
    private String userCountry;

    /**
     * Access control mode being applied
     * Determines how to interpret the 'countries' field
     */
    @JsonProperty("accessMode")
    private String accessMode;

    /**
     * Additional user properties for future extension
     */
    @JsonProperty("properties")
    private java.util.Map<String, Object> properties;
}

