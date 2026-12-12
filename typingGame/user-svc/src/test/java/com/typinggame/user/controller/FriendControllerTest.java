package com.typinggame.user.controller;

import com.typinggame.dto.friend.FriendRequestDTO;
import com.typinggame.dto.friend.FriendResponseDTO;
import com.typinggame.user.service.FriendService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 好友 Controller：申请人身份一律取自安全上下文，状态字符串只接受 accepted/rejected。
 */
class FriendControllerTest {

    private final FriendService friendService = mock(FriendService.class);
    private final FriendController controller = new FriendController();

    FriendControllerTest() {
        ReflectionTestUtils.setField(controller, "friendService", friendService);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(int userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of()));
    }

    @Test
    void getFriendListUsesCurrentUser() {
        loginAs(3);
        FriendResponseDTO friend = new FriendResponseDTO();
        friend.setUserId(5);
        when(friendService.getFriendList(3)).thenReturn(List.of(friend));

        ResponseEntity<ResultMessage<List<FriendResponseDTO>>> response = controller.getFriendList();

        assertEquals(1, response.getBody().getData().size());
    }

    @Test
    void searchUsersPassesKeyword() {
        loginAs(3);
        when(friendService.searchUsers(3, "ann")).thenReturn(List.of());

        ResponseEntity<ResultMessage<List<FriendResponseDTO>>> response = controller.searchUsers("ann");

        assertTrue(response.getBody().getData().isEmpty());
        verify(friendService).searchUsers(3, "ann");
    }

    @Test
    void sendFriendRequestUsesSenderFromContext() {
        loginAs(3);
        FriendRequestDTO request = new FriendRequestDTO();
        request.setId(8);
        when(friendService.sendFriendRequest(3, 5, "你好")).thenReturn(request);

        ResponseEntity<ResultMessage<FriendRequestDTO>> response = controller.sendFriendRequest(5, "你好");

        assertEquals(8, response.getBody().getData().getId());
    }

    @Test
    void handleRequestRoutesAcceptedAndRejected() {
        loginAs(5);
        when(friendService.acceptFriendRequest(5, 8)).thenReturn(true);
        when(friendService.rejectFriendRequest(5, 9)).thenReturn(false);

        assertEquals(true, controller.handleFriendRequest(8, "Accepted").getBody().getData());
        assertEquals(false, controller.handleFriendRequest(9, "rejected").getBody().getData());
    }

    @Test
    void handleRequestRejectsUnknownStatus() {
        loginAs(5);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> controller.handleFriendRequest(8, "pending"));

        assertEquals("Invalid status", error.getMessage());
    }

    @Test
    void blockedListAndBlockOperationsDelegate() {
        loginAs(3);
        when(friendService.getBlockedList(3)).thenReturn(List.of());

        ResponseEntity<ResultMessage<List<FriendResponseDTO>>> blocked = controller.getBlockedList();
        assertTrue(blocked.getBody().getData().isEmpty());

        controller.blockFriend(5);
        controller.unblockFriend(5);
        verify(friendService).blockFriend(3, 5);
        verify(friendService).unblockFriend(3, 5);
    }

    @Test
    void requestListAndDeleteUseCurrentUser() {
        loginAs(3);
        when(friendService.getFriendRequests(3)).thenReturn(List.of());
        when(friendService.deleteFriend(3, 5)).thenReturn(true);

        ResponseEntity<ResultMessage<List<FriendRequestDTO>>> requests = controller.getFriendRequests();
        assertTrue(requests.getBody().getData().isEmpty());
        assertEquals(true, controller.deleteFriend(5).getBody().getData());
    }
}
