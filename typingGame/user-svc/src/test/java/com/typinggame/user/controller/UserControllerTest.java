package com.typinggame.user.controller;

import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.dto.user.UserStatsDTO;
import com.typinggame.dto.user.UserUpdateDTO;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.service.UserService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户档案 Controller：验证身份取自安全上下文、出站只经 UserViewMapper，且头像仅本人可传。
 */
class UserControllerTest {

    private final UserService userService = mock(UserService.class);
    private final UserController controller = new UserController();

    UserControllerTest() {
        ReflectionTestUtils.setField(controller, "userService", userService);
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
    void getUserByIdMapsEntityToProfile() {
        when(userService.getUserById(7)).thenReturn(user(7, "ann"));

        ResponseEntity<ResultMessage<UserProfileDTO>> response = controller.getUserById(7);

        assertEquals(200, response.getBody().getCode());
        assertEquals(7, response.getBody().getData().getUserId());
        assertEquals("ann", response.getBody().getData().getUsername());
    }

    @Test
    void updateCurrentUserUsesSecurityContextUserId() {
        loginAs(7);
        UserUpdateDTO update = new UserUpdateDTO();
        update.setNickname("新昵称");
        when(userService.updateUser(7, update)).thenReturn(user(7, "ann"));

        ResponseEntity<ResultMessage<UserProfileDTO>> response = controller.updateCurrentUser(update);

        assertEquals(7, response.getBody().getData().getUserId());
        verify(userService).updateUser(7, update);
    }

    @Test
    void updateCurrentUserWithoutAuthenticationFails() {
        UserUpdateDTO update = new UserUpdateDTO();

        RuntimeException error = assertThrows(RuntimeException.class, () -> controller.updateCurrentUser(update));

        assertEquals("未登录或无法获取用户ID", error.getMessage());
    }

    @Test
    void updateUserPassesPathUserId() {
        loginAs(7);
        UserUpdateDTO update = new UserUpdateDTO();
        when(userService.updateUser(9, update)).thenReturn(user(9, "bob"));

        ResponseEntity<ResultMessage<UserProfileDTO>> response = controller.updateUser(9, update);

        assertEquals(9, response.getBody().getData().getUserId());
    }

    @Test
    void searchUsersReturnsMappedPageContent() {
        when(userService.getUsers(org.mockito.ArgumentMatchers.any(Pageable.class),
                org.mockito.ArgumentMatchers.eq("ann")))
                .thenReturn(new PageImpl<>(List.of(user(7, "ann"), user(8, "ann2"))));

        ResponseEntity<ResultMessage<List<UserProfileDTO>>> response = controller.searchUsers("ann", 0, 5);

        assertEquals(2, response.getBody().getData().size());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userService).getUsers(pageable.capture(), org.mockito.ArgumentMatchers.eq("ann"));
        assertEquals(PageRequest.of(0, 5), pageable.getValue());
    }

    @Test
    void uploadAvatarAllowedOnlyForSelf() {
        loginAs(7);
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1});
        when(userService.uploadAvatar(7, file)).thenReturn("/uploads/a.png");

        ResponseEntity<ResultMessage<String>> response = controller.uploadAvatar(7, file);

        assertEquals("/uploads/a.png", response.getBody().getData());
        assertThrows(AccessDeniedException.class, () -> controller.uploadAvatar(9, file));
    }

    @Test
    void getUserStatsReturnsServiceResult() {
        UserStatsDTO stats = new UserStatsDTO();
        stats.setUserId(7);
        when(userService.getUserGameStats(7)).thenReturn(stats);

        ResponseEntity<ResultMessage<UserStatsDTO>> response = controller.getUserStats(7);

        assertEquals(7, response.getBody().getData().getUserId());
    }

    private static UserInfo user(int id, String name) {
        UserInfo user = new UserInfo();
        user.setUserId(id);
        user.setUsername(name);
        return user;
    }
}
