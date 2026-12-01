package com.typinggame.auth.service;

import com.typinggame.auth.dto.RemoteAppDTO;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.List;

/**
 * 工作台远程应用目录查询：按登录用户角色过滤静态配置清单。
 * 授权以服务端为准（前端隐藏不等于授权）；条目配置非法时跳过，不影响其余条目。
 */
public interface RemoteAppCatalogService {

    /**
     * 返回当前登录用户可见的远程应用清单（已按 order 升序、id 次序稳定排序）。
     *
     * @param authorities JWT 过滤器写入的当前用户角色（ROLE_XXX 形式），由 controller 从安全上下文传入
     */
    List<RemoteAppDTO> listVisibleApps(Collection<? extends GrantedAuthority> authorities);
}
