package com.typinggame.admin.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台远程应用清单：/api/v1/workbench/apps 的数据源。
 * 以 {@code workbench.remote-apps.<appId>} 静态配置声明远程应用（iframe 沙箱形态），
 * key 即前端 registry.remote 注册的应用 id；无 DB 存储，配置即清单。
 * 授权语义：requiredRoles 为空 = 登录即可见；非空 = 须持有其一角色（ADMIN/USER 形式）。
 */
@Configuration
@ConfigurationProperties(prefix = "workbench")
public class RemoteAppProperties {

    /** appId -> 应用条目。保持声明顺序，便于端点输出稳定。 */
    private Map<String, AppSpec> remoteApps = new LinkedHashMap<>();

    public Map<String, AppSpec> getRemoteApps() {
        return remoteApps;
    }

    public void setRemoteApps(Map<String, AppSpec> remoteApps) {
        this.remoteApps = remoteApps;
    }

    /** 单个远程应用条目；字段与前端 WorkbenchAppManifest 远程子集对齐。 */
    public static class AppSpec {

        private String title;
        private String blurb;
        private String icon;
        private Integer order;
        private String category;
        private List<String> permissions = List.of();
        private String basePath;
        private String homePath;
        /** iframe 入口 URL，独立部署地址（必填，缺失条目被端点跳过）。 */
        private String entryUrl;
        /** postMessage 白名单来源（必填非空，空名单视为配置错误）。 */
        private List<String> allowedOrigins = List.of();
        /** 可见角色（ADMIN/USER，不带 ROLE_ 前缀）；空 = 登录即可见。 */
        private List<String> requiredRoles = List.of();

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getBlurb() {
            return blurb;
        }

        public void setBlurb(String blurb) {
            this.blurb = blurb;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }

        public Integer getOrder() {
            return order;
        }

        public void setOrder(Integer order) {
            this.order = order;
        }

        public String getCategory() {
            return category;
        }

        public void setCategory(String category) {
            this.category = category;
        }

        public List<String> getPermissions() {
            return permissions;
        }

        public void setPermissions(List<String> permissions) {
            this.permissions = permissions;
        }

        public String getBasePath() {
            return basePath;
        }

        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }

        public String getHomePath() {
            return homePath;
        }

        public void setHomePath(String homePath) {
            this.homePath = homePath;
        }

        public String getEntryUrl() {
            return entryUrl;
        }

        public void setEntryUrl(String entryUrl) {
            this.entryUrl = entryUrl;
        }

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        public List<String> getRequiredRoles() {
            return requiredRoles;
        }

        public void setRequiredRoles(List<String> requiredRoles) {
            this.requiredRoles = requiredRoles;
        }
    }
}
