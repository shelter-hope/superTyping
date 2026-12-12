package com.typinggame.admin.support.security;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 后台三分域准入策略单测：覆盖角色可见范围、数据域只读、未知接口 fail-closed 与角色分配提权保护。
 */
class AdminDomainPolicyTest {

    private static final Set<String> SUPER = Set.of("ROLE_ADMIN");
    private static final Set<String> PLATFORM = Set.of("ROLE_ADMIN", "ROLE_PLATFORM_ADMIN");
    private static final Set<String> CONTENT = Set.of("ROLE_ADMIN", "ROLE_CONTENT_ADMIN");
    private static final Set<String> DATA = Set.of("ROLE_ADMIN", "ROLE_DATA_ADMIN");
    private static final Set<String> SUPPORT = Set.of("ROLE_ADMIN", "ROLE_SUPPORT");
    private static final Set<String> REVIEWER = Set.of("ROLE_ADMIN", "ROLE_CONTENT_REVIEWER");

    @Test
    void superAdminCanAccessAllDomains() {
        assertTrue(AdminDomainPolicy.isAllowed("/users", "PATCH", SUPER));
        assertTrue(AdminDomainPolicy.isAllowed("/game-rules", "PUT", SUPER));
        assertTrue(AdminDomainPolicy.isAllowed("/overview", "GET", SUPER));
        assertTrue(AdminDomainPolicy.isAllowed("/game-records", "POST", SUPER));
    }

    @Test
    void platformAdminCanOnlyAccessPlatformDomain() {
        assertTrue(AdminDomainPolicy.isAllowed("/users", "PATCH", PLATFORM));
        assertTrue(AdminDomainPolicy.isAllowed("/system-params", "PUT", PLATFORM));
        assertTrue(AdminDomainPolicy.isAllowed("/operation-logs", "GET", PLATFORM));
        assertFalse(AdminDomainPolicy.isAllowed("/game-rules", "GET", PLATFORM));
        assertFalse(AdminDomainPolicy.isAllowed("/system-notifications", "POST", PLATFORM));
        assertFalse(AdminDomainPolicy.isAllowed("/overview", "GET", PLATFORM));
    }

    @Test
    void contentAdminCanOnlyAccessContentDomain() {
        assertTrue(AdminDomainPolicy.isAllowed("/system-notifications", "POST", CONTENT));
        assertTrue(AdminDomainPolicy.isAllowed("/game-rules", "PUT", CONTENT));
        assertTrue(AdminDomainPolicy.isAllowed("/system-dictionary-words", "POST", CONTENT));
        assertFalse(AdminDomainPolicy.isAllowed("/users", "GET", CONTENT));
        assertFalse(AdminDomainPolicy.isAllowed("/overview", "GET", CONTENT));
    }

    @Test
    void dataAdminIsReadOnlyInDataDomain() {
        assertTrue(AdminDomainPolicy.isAllowed("/overview", "GET", DATA));
        assertTrue(AdminDomainPolicy.isAllowed("/game-records", "GET", DATA));
        assertTrue(AdminDomainPolicy.isAllowed("/character-stats", "GET", DATA));
        assertFalse(AdminDomainPolicy.isAllowed("/game-records", "POST", DATA));
        assertFalse(AdminDomainPolicy.isAllowed("/overview", "DELETE", DATA));
        assertFalse(AdminDomainPolicy.isAllowed("/users", "GET", DATA));
        assertFalse(AdminDomainPolicy.isAllowed("/system-notifications", "GET", DATA));
    }

    @Test
    void supportCanOnlyReadPlatformUsers() {
        assertTrue(AdminDomainPolicy.isAllowed("/users", "GET", SUPPORT));
        assertTrue(AdminDomainPolicy.isAllowed("/users/12", "GET", SUPPORT));
        assertFalse(AdminDomainPolicy.isAllowed("/users/12/status", "PATCH", SUPPORT));
        assertFalse(AdminDomainPolicy.isAllowed("/users/12/role", "PATCH", SUPPORT));
        assertFalse(AdminDomainPolicy.isAllowed("/system-params", "GET", SUPPORT));
        assertFalse(AdminDomainPolicy.isAllowed("/overview", "GET", SUPPORT));
        assertFalse(AdminDomainPolicy.isAllowed("/game-rules", "GET", SUPPORT));
    }

    @Test
    void contentReviewerCanOnlyReadContent() {
        assertTrue(AdminDomainPolicy.isAllowed("/game-rules", "GET", REVIEWER));
        assertTrue(AdminDomainPolicy.isAllowed("/system-notifications", "GET", REVIEWER));
        assertTrue(AdminDomainPolicy.isAllowed("/system-dictionaries", "GET", REVIEWER));
        assertFalse(AdminDomainPolicy.isAllowed("/game-rules", "PUT", REVIEWER));
        assertFalse(AdminDomainPolicy.isAllowed("/system-notifications", "POST", REVIEWER));
        assertFalse(AdminDomainPolicy.isAllowed("/users", "GET", REVIEWER));
        assertFalse(AdminDomainPolicy.isAllowed("/overview", "GET", REVIEWER));
    }

    @Test
    void newScopedRolesAreNotTreatedAsSuperAdmin() {
        assertFalse(AdminDomainPolicy.isSuperAdmin(SUPPORT));
        assertFalse(AdminDomainPolicy.isSuperAdmin(REVIEWER));
    }

    @Test
    void unknownAdminPathFailsClosedToPlatform() {
        assertEquals(AdminDomain.PLATFORM, AdminDomainPolicy.domainOf("/new-endpoint"));
        assertFalse(AdminDomainPolicy.isAllowed("/new-endpoint", "GET", CONTENT));
        assertFalse(AdminDomainPolicy.isAllowed("/new-endpoint", "GET", DATA));
        assertTrue(AdminDomainPolicy.isAllowed("/new-endpoint", "GET", PLATFORM));
    }

    @Test
    void onlySuperAdminCanAssignRoles() {
        assertTrue(AdminDomainPolicy.requiresSuperAdmin("/users/12/role", "PATCH"));
        assertTrue(AdminDomainPolicy.isAllowed("/users/12/role", "PATCH", SUPER));
        assertFalse(AdminDomainPolicy.isAllowed("/users/12/role", "PATCH", PLATFORM));
        assertFalse(AdminDomainPolicy.isAllowed("/users/12/role", "PATCH", CONTENT));
        assertTrue(AdminDomainPolicy.isAllowed("/users/12/status", "PATCH", PLATFORM));
    }

    @Test
    void apiKeysArePlatformReadableButOnlySuperAdminCanWrite() {
        assertTrue(AdminDomainPolicy.isAllowed("/api-keys", "GET", PLATFORM));
        assertTrue(AdminDomainPolicy.isAllowed("/api-keys", "GET", SUPER));
        assertFalse(AdminDomainPolicy.isAllowed("/api-keys", "POST", PLATFORM));
        assertFalse(AdminDomainPolicy.isAllowed("/api-keys/12", "DELETE", PLATFORM));
        assertTrue(AdminDomainPolicy.isAllowed("/api-keys", "POST", SUPER));
        assertTrue(AdminDomainPolicy.isAllowed("/api-keys/12", "DELETE", SUPER));
        assertFalse(AdminDomainPolicy.isAllowed("/api-keys", "GET", CONTENT));
        assertEquals(AdminDomain.PLATFORM, AdminDomainPolicy.domainOf("/api-keys"));
    }

    @Test
    void subRoleTokenIsNotTreatedAsSuperAdminEvenWithAdminAuthority() {
        assertFalse(AdminDomainPolicy.isSuperAdmin(PLATFORM));
        assertFalse(AdminDomainPolicy.isSuperAdmin(CONTENT));
        assertFalse(AdminDomainPolicy.isSuperAdmin(DATA));
        assertTrue(AdminDomainPolicy.isSuperAdmin(SUPER));
    }

    @Test
    void domainMappingCoversOrderedPrefixes() {
        assertEquals(AdminDomain.DATA, AdminDomainPolicy.domainOf("/leaderboard-entries"));
        assertEquals(AdminDomain.DATA, AdminDomainPolicy.domainOf("/user-model-adapt-logs/trend"));
        assertEquals(AdminDomain.DATA, AdminDomainPolicy.domainOf("/ai-usage"));
        assertEquals(AdminDomain.CONTENT, AdminDomainPolicy.domainOf("/system-dictionaries"));
        assertEquals(AdminDomain.CONTENT, AdminDomainPolicy.domainOf("/system-monster-common-configs"));
        assertEquals(AdminDomain.PLATFORM, AdminDomainPolicy.domainOf("/users/1/status"));
        assertEquals(AdminDomain.PLATFORM, AdminDomainPolicy.domainOf("/lab/presets"));
    }
}
