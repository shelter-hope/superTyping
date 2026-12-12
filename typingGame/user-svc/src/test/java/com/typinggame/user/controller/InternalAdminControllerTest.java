package com.typinggame.user.controller;

import com.typinggame.user.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户域内部管理 API：admin-svc 代理依赖其返回结构与失败分支（用户不存在时 400）。
 */
class InternalAdminControllerTest {

    private final InternalAdminService internalAdminService = mock(InternalAdminService.class);
    private final InternalAdminController controller = new InternalAdminController(internalAdminService);

    @Test
    void userListPassesQueryParameters() {
        Map<String, Object> data = Map.of("total", 1);
        when(internalAdminService.getUsers(2, 50, "ann", "admin", 1)).thenReturn(data);

        ResponseEntity<ResultMessage<Map<String, Object>>> response =
                controller.users(2, 50, "ann", "admin", 1);

        assertEquals(data, response.getBody().getData());
    }

    @Test
    void updateRoleReturnsBadRequestWhenUserMissing() {
        when(internalAdminService.updateUserRole(7, "admin")).thenReturn(true);
        when(internalAdminService.updateUserRole(8, "user")).thenReturn(false);

        ResponseEntity<ResultMessage<Void>> ok =
                controller.updateRole(7, Map.of("role", "admin"));
        ResponseEntity<ResultMessage<Void>> missing =
                controller.updateRole(8, Map.of("role", "user"));

        assertEquals(HttpStatus.OK, ok.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("用户不存在", missing.getBody().getMsg());
    }

    @Test
    void updateStatusAndProfileDelegate() {
        ResponseEntity<ResultMessage<Void>> status =
                controller.updateStatus(7, Map.of("status", 0));
        controller.updateProfile(7, Map.of("nickname", "小安", "signature", "签名"));

        assertEquals(HttpStatus.OK, status.getStatusCode());
        verify(internalAdminService).updateUserStatus(7, 0);
        verify(internalAdminService).updateUserProfile(7, "小安", "签名");
    }

    @Test
    void readEndpointsWrapServiceMaps() {
        Map<String, Object> empty = Map.of();
        when(internalAdminService.getOverview()).thenReturn(empty);
        when(internalAdminService.getFriendRelations(1, 20, 3, 5, 1)).thenReturn(empty);
        when(internalAdminService.getUserAppConfigs(1, 20, 3)).thenReturn(empty);
        when(internalAdminService.getUserDailyStats(1, 20, 3)).thenReturn(empty);
        when(internalAdminService.getUserInfoSnapshots(1, 20, 3)).thenReturn(empty);

        assertEquals(200, controller.overview().getBody().getCode());
        assertEquals(200, controller.friendRelations(1, 20, 3, 5, 1).getBody().getCode());
        assertEquals(200, controller.userAppConfigs(1, 20, 3).getBody().getCode());
        assertEquals(200, controller.userDailyStats(1, 20, 3).getBody().getCode());
        assertEquals(200, controller.userInfoSnapshots(1, 20, 3).getBody().getCode());
    }
}
