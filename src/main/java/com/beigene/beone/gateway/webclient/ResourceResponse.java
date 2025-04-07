package com.beigene.beone.gateway.webclient;

import com.beigene.beone.framework.constant.model.YesNoEnum;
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
}
