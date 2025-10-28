package com.beigene.beone.gateway.webclient;

import com.beigene.beone.framework.constant.model.YesNoEnum;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Date;
import java.util.List;

@Data
public class ResourceResponse {

    private String resourceId;
    private String resourceName;
    private String resourceCode;
    private String resourceDesc;
    private String resourceUrl;
    private String resourceIcon;
    private String parentId;
    private List<ResourceResponse> children;
    private Integer orderNum;
    private ResourceTypeEnum resourceType;
    private YesNoEnum enableFlag;
    private Date createTime;
    private Date updateTime;
    private String createUser;
    private String updateUser;

    @JsonCreator
    public ResourceResponse(
            @JsonProperty("ResourceId") String resourceId,
            @JsonProperty("ResourceName") String resourceName,
            @JsonProperty("ResourceCode") String resourceCode,
            @JsonProperty("ResourceDesc") String resourceDesc,
            @JsonProperty("ResourceUrl") String resourceUrl,
            @JsonProperty("ResourceIcon") String resourceIcon,
            @JsonProperty("ParentId") String parentId,
            @JsonProperty("Children") List<ResourceResponse> children,
            @JsonProperty("OrderNum") Integer orderNum,
            @JsonProperty("ResourceType") ResourceTypeEnum resourceType,
            @JsonProperty("EnableFlag") YesNoEnum enableFlag,
            @JsonProperty("CreateTime") Date createTime,
            @JsonProperty("UpdateTime") Date updateTime,
            @JsonProperty("CreateUser") String createUser,
            @JsonProperty("UpdateUser") String updateUser) {

        this.resourceId = resourceId;
        this.resourceName = resourceName;
        this.resourceCode = resourceCode;
        this.resourceDesc = resourceDesc;
        this.resourceUrl = resourceUrl;
        this.resourceIcon = resourceIcon;
        this.parentId = parentId;
        this.children = children;
        this.orderNum = orderNum;
        this.resourceType = resourceType;
        this.enableFlag = enableFlag;
        this.createTime = createTime;
        this.updateTime = updateTime;
        this.createUser = createUser;
        this.updateUser = updateUser;
    }
}