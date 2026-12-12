package com.typinggame.chat.service.friends;

import com.typinggame.chat.support.client.UserSvcCanMessageAdapter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 好友鉴权门面：user-svc 失败一律按非好友拒绝，绝不静默放行；废弃 auth-mode 只记录日志。
 */
class CanMessageGuardTest {

    private final UserSvcCanMessageAdapter remote = mock(UserSvcCanMessageAdapter.class);

    @Test
    void canMessageDelegatesToUserService() {
        when(remote.canMessage(1, 2)).thenReturn(true);

        assertTrue(new CanMessageGuard(remote, "user-svc").canMessage(1, 2));
    }

    @Test
    void userServiceFailureRejectsAsNotFriend() {
        when(remote.canMessage(1, 2)).thenThrow(new IllegalStateException("user-svc 超时"));

        assertFalse(new CanMessageGuard(remote, "user-svc").canMessage(1, 2));
    }

    @Test
    void deprecatedAuthModeStillUsesUserService() {
        when(remote.canMessage(1, 2)).thenReturn(true);

        assertTrue(new CanMessageGuard(remote, " local ").canMessage(1, 2));
        assertTrue(new CanMessageGuard(remote, null).canMessage(1, 2));
    }

    @Test
    void assertCanMessageThrowsForNonFriend() {
        when(remote.canMessage(1, 2)).thenReturn(false);

        CanMessageGuard guard = new CanMessageGuard(remote, "user-svc");
        assertThrows(IllegalArgumentException.class, () -> guard.assertCanMessage(1, 2));
    }

    @Test
    void assertCanMessagePassesForFriend() {
        when(remote.canMessage(1, 2)).thenReturn(true);

        assertDoesNotThrow(() -> new CanMessageGuard(remote, "user-svc").assertCanMessage(1, 2));
    }
}
