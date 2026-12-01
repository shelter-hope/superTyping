package com.typinggame.auth.controller;

import com.typinggame.auth.dto.RemoteAppDTO;
import com.typinggame.auth.service.RemoteAppCatalogService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 工作台远程应用目录（Phase 3.4）：GET /api/v1/workbench/apps，网关经 /api/v1/workbench/** 路由到本服务。
 * 鉴权前提：登录必需（SecurityConfig anyRequest().authenticated() 兜底，未登录 401，匿名被拒绝）；
 * 关键副作用：无（纯读）；授权语义：条目 requiredRoles 为空=登录即可见，非空=须持有其一。
 */
@RestController
@RequestMapping("/api/v1/workbench")
public class WorkbenchAppsController {

    private final RemoteAppCatalogService remoteAppCatalogService;

    public WorkbenchAppsController(RemoteAppCatalogService remoteAppCatalogService) {
        this.remoteAppCatalogService = remoteAppCatalogService;
    }

    /**
     * 登录用户可见的远程应用清单（空配置/无可见条目返回 []，符合空列表约定）。
     * 到达本方法即登录态成立，可直接取安全上下文中的 authorities。
     */
    @GetMapping("/apps")
    public ResponseEntity<ResultMessage<List<RemoteAppDTO>>> listApps() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        List<RemoteAppDTO> apps = remoteAppCatalogService.listVisibleApps(authentication.getAuthorities());
        return ResponseEntity.ok(ResultMessage.success(apps));
    }
}
