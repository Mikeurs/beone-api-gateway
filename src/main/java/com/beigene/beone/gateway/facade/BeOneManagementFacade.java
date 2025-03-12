package com.beigene.beone.gateway.facade;

import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
import feign.Headers;
import feign.Param;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

@FeignClient(contextId = "beone-management", name = "beone-management")
@Headers("Content-Type: application/json")
public interface BeOneManagementFacade {

    @PostMapping(value = "/me/{applicationId}/permission")
    @Headers({
            Constants.HEADER_USER + ": {user}"
    })
    ApiResult<List<ResourceResponse>> PermissionAsync(@PathVariable("applicationId") String applicationId, @Param String user);

    @PostMapping(value = "/me/groups")
    @Headers({
            Constants.HEADER_USER + ": {user}"
    })
    ApiResult<List<GroupResponse>> GroupsAsync(@Param String user);
}
