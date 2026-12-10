package com.typinggame.admin.service.impl;

import com.typinggame.admin.config.RemoteAppProperties;
import com.typinggame.admin.dto.RemoteAppDTO;
import com.typinggame.admin.dto.RemoteAppEntryDTO;
import com.typinggame.admin.service.RemoteAppCatalogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 远程应用目录实现：workbench.remote-apps 静态配置 -> 角色过滤 -> DTO 装配。
 * 无 DB 读取，「读失败降级」体现为：单条配置非法（缺 entryUrl/allowedOrigins）时
 * 告警跳过该条目，其余条目照常返回，清单永不因个别条目中断。
 */
@Service
public class RemoteAppCatalogServiceImpl implements RemoteAppCatalogService {

    private static final Logger log = LoggerFactory.getLogger(RemoteAppCatalogServiceImpl.class);

    /** JWT authorities 使用 ROLE_ 前缀；配置侧以裸角色名（ADMIN/USER）声明。 */
    private static final String ROLE_PREFIX = "ROLE_";

    /** 沙箱形态当前仅支持 iframe（对应前端 RemoteAppEntry.sandbox 联合类型唯一成员）。 */
    private static final String SANDBOX_IFRAME = "iframe";

    private final RemoteAppProperties properties;

    public RemoteAppCatalogServiceImpl(RemoteAppProperties properties) {
        this.properties = properties;
    }

    @Override
    public List<RemoteAppDTO> listVisibleApps(Collection<? extends GrantedAuthority> authorities) {
        Set<String> heldRoles = authorities == null ? Set.of() : authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return properties.getRemoteApps().entrySet().stream()
                // 角色门禁在装配前判断，避免无权条目进入告警与输出
                .filter(entry -> isAuthorized(entry.getValue(), heldRoles))
                .map(entry -> toDto(entry.getKey(), entry.getValue()))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(RemoteAppDTO::getOrder,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(RemoteAppDTO::getId))
                .toList();
    }

    /**
     * 角色门禁：requiredRoles 为空 = 登录即可见（能过 SecurityConfig authenticated 已证明登录态）；
     * 非空 = 须持有其一。统一补 ROLE_ 前缀与 JWT authorities 比较。
     */
    private boolean isAuthorized(RemoteAppProperties.AppSpec spec, Set<String> heldRoles) {
        List<String> required = spec.getRequiredRoles();
        if (required == null || required.isEmpty()) {
            return true;
        }
        for (String role : required) {
            if (heldRoles.contains(ROLE_PREFIX + role.trim().toUpperCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** 单条配置装配；entryUrl/allowedOrigins 缺失视为配置错误（iframe 白名单不可为空），告警跳过。 */
    private RemoteAppDTO toDto(String appId, RemoteAppProperties.AppSpec spec) {
        if (!StringUtils.hasText(spec.getEntryUrl())
                || spec.getAllowedOrigins() == null
                || spec.getAllowedOrigins().isEmpty()) {
            log.warn("远程应用 {} 配置不完整（entryUrl 与 allowedOrigins 必填），已从 /api/v1/workbench/apps 清单跳过", appId);
            return null;
        }
        RemoteAppDTO dto = new RemoteAppDTO();
        dto.setId(appId);
        dto.setTitle(spec.getTitle());
        dto.setBlurb(spec.getBlurb());
        dto.setIcon(spec.getIcon());
        dto.setOrder(spec.getOrder());
        dto.setCategory(spec.getCategory());
        dto.setPermissions(spec.getPermissions());
        dto.setBasePath(spec.getBasePath());
        dto.setHomePath(spec.getHomePath());
        RemoteAppEntryDTO remote = new RemoteAppEntryDTO();
        remote.setEntryUrl(spec.getEntryUrl());
        remote.setAllowedOrigins(spec.getAllowedOrigins());
        remote.setSandbox(SANDBOX_IFRAME);
        dto.setRemote(remote);
        return dto;
    }
}
