package com.beigene.beone.gateway.filter.permission;

import com.alibaba.nacos.api.naming.NamingService;
import com.beigene.beone.framework.constant.model.ApiResult;
import com.beigene.beone.framework.constant.model.Constants;
import com.beigene.beone.framework.constant.model.User;
import com.beigene.beone.gateway.constant.ResultCodeEnum;
import com.beigene.beone.gateway.facade.BeOneManagementFacade;
import com.beigene.beone.gateway.facade.ResourceResponse;
import com.beigene.beone.gateway.filter.AbstractValidatorGatewayFilterFactory;
import com.beigene.beone.gateway.util.JsonUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.List;

@Slf4j
@Component
public class PermissionValidatorGatewayFilterFactory extends AbstractValidatorGatewayFilterFactory<PermissionValidatorProperties> {

    @Autowired
    private NamingService namingService;

    private BeOneManagementFacade beOneManagementFacade;

    @Value("${beone.management.service.name:beone-management}")
    private String beoneManagementServiceName;

    @Value("${beone.management.service.group:BEONE_GROUP}")
    private String beoneManagementServiceGroup;

    public PermissionValidatorGatewayFilterFactory(PermissionValidatorProperties config, @Lazy BeOneManagementFacade beOneManagementFacade) {
        super(PermissionValidatorProperties.class, config);
        this.beOneManagementFacade = beOneManagementFacade;
    }

    @Override
    public GatewayFilter apply(PermissionValidatorProperties config) {
        return (exchange, chain) -> {
            String targetUriPath = exchange.getRequest().getURI().getPath();
            log.info("##PermissionValidatorGatewayFilterFactory## receive request, uri = {}", targetUriPath);
            if (isIgnoreURI(targetUriPath)) {
                log.info("##PermissionValidatorGatewayFilterFactory## is ignore uri, not need to check permission.");
                return goNext(exchange, chain);
            }
            PathContainer pathContainer = PathContainer.parsePath(targetUriPath, PathContainer.Options.HTTP_PATH);
            String requestURI = pathContainer.subPath(2).value();
            String applicationId = config.getApplicationId();
            User user = (User) getBeOneVariable(exchange, Constants.HEADER_USER);
            ApiResult<List<ResourceResponse>> permissionResult = beOneManagementFacade.PermissionAsync(applicationId, JsonUtil.serialize(user));
            if (permissionResult.getCode() .equalsIgnoreCase(ApiResult.OK)) {
                PathPatternParser parser = PathPatternParser.defaultInstance;
                PathPattern parse = parser.parse(requestURI);
                if (checkPermission(parse, permissionResult.getData())) {
                    log.info("##PermissionValidatorGatewayFilterFactory## permission check pass, uri = {}", targetUriPath);
                    return goNext(exchange, chain);
                }
            }
            log.info("##PermissionValidatorGatewayFilterFactory## permission check failed, uri = {}", targetUriPath);
            return responseInvalidRequest(exchange, ResultCodeEnum.FORBIDDEN);
        };
    }

    private boolean checkPermission(PathPattern uri, List<ResourceResponse> resourceResponses) {
        if (resourceResponses == null || resourceResponses.isEmpty()) {
            return false;
        }
        for (ResourceResponse resourceResponse : resourceResponses) {
            if (uri.matches(PathContainer.parsePath(resourceResponse.getResourceUrl(), PathContainer.Options.HTTP_PATH))) {
                return true;
            }
            return checkPermission(uri, resourceResponse.getChildren());
        }
        return false;
    }

}
