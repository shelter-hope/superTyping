package com.typinggame.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/**
 * 票据交换（/api/v1/auth/tickets/exchange）的第三方应用白名单与授权范围配置。
 * 外置到 application-local.yml 的 auth.ticket.clients，新增接入方只加配置不改代码；
 * scope 为空列表表示该应用不申请任何数据域（仅换取身份标识）。
 * 该类为纯配置载体，不可变使用（启动后只读）。
 */
@Configuration
@ConfigurationProperties(prefix = "auth.ticket")
public class TicketClientProperties {

    /** appId -> 应用授权配置；key 即票据交换请求中的 appId。 */
    private Map<String, ClientSpec> clients = Map.of();

    public Map<String, ClientSpec> getClients() {
        return clients;
    }

    public void setClients(Map<String, ClientSpec> clients) {
        this.clients = clients;
    }

    public static class ClientSpec {
        /** 该应用可申请的 scope 列表（签发 token 时写入 scope claim）。 */
        private List<String> scopes = List.of();

        public List<String> getScopes() {
            return scopes;
        }

        public void setScopes(List<String> scopes) {
            this.scopes = scopes;
        }
    }
}
