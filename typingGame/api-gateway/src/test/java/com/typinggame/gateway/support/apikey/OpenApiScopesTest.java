package com.typinggame.gateway.support.apikey;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 开放路径 scope 映射：前缀匹配、子路径继承、未登记路径拒绝。 */
class OpenApiScopesTest {

    @Test
    void mapsRegisteredPrefixesToScopes() {
        assertEquals(OpenApiScopes.SCOPE_LEADERBOARD_READ, OpenApiScopes.requiredScope("/api/v1/open/leaderboard"));
        assertEquals(OpenApiScopes.SCOPE_LEADERBOARD_READ,
                OpenApiScopes.requiredScope("/api/v1/open/leaderboard/period"));
        assertEquals(OpenApiScopes.SCOPE_DICTIONARY_READ, OpenApiScopes.requiredScope("/api/v1/open/dictionaries"));
        assertEquals(OpenApiScopes.SCOPE_DICTIONARY_READ,
                OpenApiScopes.requiredScope("/api/v1/open/dictionaries/files/a.txt"));
    }

    @Test
    void rejectsUnregisteredOrLookalikePaths() {
        assertNull(OpenApiScopes.requiredScope("/api/v1/open/unregistered"));
        assertNull(OpenApiScopes.requiredScope("/api/v1/open/leaderboardx"));
        assertNull(OpenApiScopes.requiredScope("/api/v1/leaderboard"));
        assertNull(OpenApiScopes.requiredScope(null));
    }
}
