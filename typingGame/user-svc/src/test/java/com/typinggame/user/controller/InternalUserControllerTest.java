package com.typinggame.user.controller;

import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.dto.user.UserProfilesQueryDTO;
import com.typinggame.user.dto.InternalUserCreateDTO;
import com.typinggame.user.service.InternalUserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 集群内用户接口：auth-svc 登录/注册、game-core 结算回写都依赖其 404 与幂等语义。
 */
class InternalUserControllerTest {

    private final InternalUserService internalUserService = mock(InternalUserService.class);
    private final InternalUserController controller = new InternalUserController(internalUserService);

    @Test
    void profileReturnsNotFoundWhenMissing() {
        UserProfileDTO profile = UserProfileDTO.builder().userId(7).username("ann").build();
        when(internalUserService.getProfile(7)).thenReturn(profile);
        when(internalUserService.getProfile(8)).thenReturn(null);

        assertEquals(7, controller.profile(7).getBody().getUserId());
        assertEquals(HttpStatus.NOT_FOUND, controller.profile(8).getStatusCode());
    }

    @Test
    void byUsernameReturnsNotFoundWhenMissing() {
        UserProfileDTO profile = UserProfileDTO.builder().userId(7).build();
        when(internalUserService.getByUsername("ann")).thenReturn(profile);
        when(internalUserService.getByUsername("ghost")).thenReturn(null);

        assertEquals(7, controller.byUsername("ann").getBody().getUserId());
        assertEquals(HttpStatus.NOT_FOUND, controller.byUsername("ghost").getStatusCode());
    }

    @Test
    void createDelegatesToService() {
        InternalUserCreateDTO create = new InternalUserCreateDTO();
        create.setUsername("ann");
        create.setNickname("小安");
        UserProfileDTO profile = UserProfileDTO.builder().userId(7).build();
        when(internalUserService.createUser(create)).thenReturn(profile);

        assertEquals(7, controller.create(create).getBody().getUserId());
    }

    @Test
    void deleteAndLastLoginReturnOperationFlags() {
        when(internalUserService.deleteUser(7)).thenReturn(true);

        ResponseEntity<Map<String, Object>> deleted = controller.delete(7);
        ResponseEntity<Map<String, Object>> touched = controller.touchLastLogin(7);

        assertEquals(true, deleted.getBody().get("deleted"));
        assertEquals(true, touched.getBody().get("updated"));
        verify(internalUserService).touchLastLogin(7);
    }

    @Test
    void batchProfilesToleratesNullQuery() {
        UserProfilesQueryDTO query = new UserProfilesQueryDTO(List.of(7, 8));
        when(internalUserService.getProfiles(List.of())).thenReturn(List.of());
        when(internalUserService.getProfiles(List.of(7, 8)))
                .thenReturn(List.of(UserProfileDTO.builder().userId(7).build()));

        assertTrue(controller.profiles(null).getBody().isEmpty());
        assertEquals(1, controller.profiles(query).getBody().size());
    }

    @Test
    void idsAndExistsDelegate() {
        when(internalUserService.getAllUserIds()).thenReturn(List.of(1, 2));
        when(internalUserService.exists(7)).thenReturn(true);

        assertEquals(List.of(1, 2), controller.ids().getBody());
        assertEquals(true, controller.exists(7).getBody().get("exists"));
    }

    @Test
    void applyGameSummaryReturnsNotFoundWhenMissing() {
        UserGameSummaryDTO summary = new UserGameSummaryDTO();
        when(internalUserService.applyGameSummary(7, summary))
                .thenReturn(UserProfileDTO.builder().userId(7).build());
        when(internalUserService.applyGameSummary(8, summary)).thenReturn(null);

        assertEquals(7, controller.applyGameSummary(7, summary).getBody().getUserId());
        assertEquals(HttpStatus.NOT_FOUND, controller.applyGameSummary(8, summary).getStatusCode());
    }

    @Test
    void upsertDailyStatsReturnsUpdatedFlag() {
        DailyStatsUpdateDTO update = new DailyStatsUpdateDTO();
        update.setTotalScore(100);

        assertEquals(true, controller.upsertDailyStats(7, update).getBody().get("updated"));
        verify(internalUserService).upsertDailyStats(7, update);
    }
}
