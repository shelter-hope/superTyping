package com.typinggame.admin.service;

import com.typinggame.admin.dto.RemoteAppDTO;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.List;

/**
 * 工作台远程应用目录查询：按登录用户角色过滤静态配置清单。
 * 归属 admin-svc（应用目录属配置/运营侧，认证服务只对身份负责）；授权以服务端为准。
 */
public interface RemoteAppCatalogService {

    /**
     * 返回当前登录用户可见的远程应用清单（已按 order 升序、id 次序稳定排序）。
     *
     * @param authorities JWT 过滤器写入的当前用户角色（ROLE_XXX 形式），由 controller 从安全上下文传入
     */
    List<RemoteAppDTO> listVisibleApps(Collection<? extends GrantedAuthority> authorities);
}
