package com.beigene.beone.gateway.service;

import org.springframework.cloud.gateway.route.RouteDefinition;

public interface RouteService {
    /**
     * 更新路由配置
     *
     */
    void update(RouteDefinition routeDefinition);
    /**
     * 添加路由配置
     *
     */
    void add(RouteDefinition routeDefinition);
}
