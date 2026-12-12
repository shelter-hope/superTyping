package com.typinggame.auth.support.mfa;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * MFA 启用策略：哪些角色必须启用双因素认证由配置决定，默认空（全员可选）。
 * 强制语义：登录仍允许密码通过，但访问业务接口前必须先完成绑定（见 JWT mfaEnrollmentRequired 声明）。
 */
@Component
public class MfaPolicy {

    private final Set<String> requiredRoles;
    private final String issuer;
    private final int recoveryCodeCount;

    public MfaPolicy(@Value("${auth.mfa.required-roles:}") String requiredRoles,
                     @Value("${auth.mfa.issuer:键域 KeyDom}") String issuer,
                     @Value("${auth.mfa.recovery-code-count:8}") int recoveryCodeCount) {
        this.requiredRoles = parseRoles(requiredRoles);
        this.issuer = issuer == null || issuer.isBlank() ? "键域 KeyDom" : issuer.trim();
        this.recoveryCodeCount = Math.max(4, Math.min(10, recoveryCodeCount));
    }

    /** 角色是否被要求启用 MFA；未知/空角色一律不强制。 */
    public boolean isRequired(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        return requiredRoles.contains(role.trim().toLowerCase(Locale.ROOT));
    }

    public String issuer() {
        return issuer;
    }

    public int recoveryCodeCount() {
        return recoveryCodeCount;
    }

    private Set<String> parseRoles(String value) {
        if (value == null || value.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .map(item -> item.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
