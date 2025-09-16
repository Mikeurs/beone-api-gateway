package com.beigene.beone.gateway.webclient;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserResponse {
    private String userId;
    private String avatar;
    private String[] businessPhones;
    private String displayName;
    private String givenName;
    private String jobTitle;
    private String mail;
    private String mobilePhone;
    private String officeLocation;
    private String preferredLanguage;
    private String surname;
    private String userPrincipalName;
    private String thirdPartyId;
    private String sourceFrom;
    private String department;
    private String usageLocation;
    private YesNoEnum adminFlag = YesNoEnum.N;
    private YesNoEnum enableFlag;
    private YesNoEnum exemptFlag = YesNoEnum.N;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private String createUser;
    private String updateUser;
}
