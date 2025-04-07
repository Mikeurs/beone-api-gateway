package com.beigene.beone.gateway.webclient;

import com.beigene.beone.framework.constant.model.YesNoEnum;
import lombok.Data;

import java.util.Date;

@Data
public class GroupResponse {
    private String id;
    private String name;
    private String alias;
    private String groupId;
    private String classification;
    private String avatar;
    private String description;
    private String displayName;
    private String groupTypes;
    private String mail;
    private String mailEnabled;
    private String mailNickname;
    private String preferredLanguage;
    private String preferredDataLocation;
    private String thirdPartyId;
    private String sourceFrom;
    private YesNoEnum enableFlag;
    private Date createTime;
    private Date updateTime;
    private String createUser;
    private String updateUser;
}
