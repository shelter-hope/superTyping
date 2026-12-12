package com.typinggame.user.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.FriendRelationRepository;
import com.typinggame.user.repository.UserAppConfigRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.repository.UserInfoRepository;
import com.typinggame.user.repository.UserInfoSnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalAdminServiceImplTest {

    private UserInfoRepository userInfoRepository;
    private FriendRelationRepository friendRelationRepository;
    private UserAppConfigRepository userAppConfigRepository;
    private UserDailyStatsRepository userDailyStatsRepository;
    private UserInfoSnapshotRepository userInfoSnapshotRepository;
    private InternalAdminServiceImpl service;
    private UserInfo user;

    @BeforeEach
    void setUp() {
        userInfoRepository = mock(UserInfoRepository.class);
        friendRelationRepository = mock(FriendRelationRepository.class);
        userAppConfigRepository = mock(UserAppConfigRepository.class);
        userDailyStatsRepository = mock(UserDailyStatsRepository.class);
        userInfoSnapshotRepository = mock(UserInfoSnapshotRepository.class);
        service = new InternalAdminServiceImpl(userInfoRepository, friendRelationRepository,
                userAppConfigRepository, userDailyStatsRepository, userInfoSnapshotRepository);
        user = new UserInfo();
        user.setUserId(9);
        user.setRole("user");
        user.setNickname("old");
        when(userInfoRepository.findById(9)).thenReturn(Optional.of(user));
    }

    @Test
    void disablesRegularUser() {
        service.updateUserStatus(9, UserInfo.STATUS_DISABLED);

        assertEquals(UserInfo.STATUS_DISABLED, user.getStatus());
        verify(userInfoRepository).save(user);
    }

    @Test
    void refusesToDisableAdmin() {
        user.setRole("admin");

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.updateUserStatus(9, UserInfo.STATUS_DISABLED));

        assertEquals(400, e.getCode());
        verify(userInfoRepository, never()).save(any());
    }

    @Test
    void refusesToDisableDomainAdmin() {
        user.setRole("platform_admin");

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.updateUserStatus(9, UserInfo.STATUS_DISABLED));

        assertEquals(400, e.getCode());
        verify(userInfoRepository, never()).save(any());
    }

    @Test
    void acceptsDomainAdminRoleAssignment() {
        assertTrue(service.updateUserRole(9, "content_admin"));
        assertEquals("content_admin", user.getRole());
    }

    @Test
    void rejectsUnknownRoleAssignment() {
        assertThrows(BusinessException.class, () -> service.updateUserRole(9, "root"));
        assertEquals("user", user.getRole());
    }

    @Test
    void rejectsUnknownStatus() {
        assertThrows(BusinessException.class, () -> service.updateUserStatus(9, 2));
    }

    @Test
    void updatesProfileOfTargetUser() {
        service.updateUserProfile(9, "  new  ", "hello");

        assertEquals("new", user.getNickname());
        assertEquals("hello", user.getSignature());
        verify(userInfoRepository).save(user);
    }

    @Test
    void rejectsBlankNickname() {
        assertThrows(BusinessException.class, () -> service.updateUserProfile(9, "   ", null));
        assertEquals("old", user.getNickname());
    }

    @Test
    void listsUsersWithFiltersAndClampedPaging() {
        when(userInfoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user)));

        Map<String, Object> result = service.getUsers(0, 1000, " ann ", "user", UserInfo.STATUS_ACTIVE);

        assertTrue(result.containsKey("users"));
        assertEquals(1L, result.get("total"));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userInfoRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(200, pageable.getValue().getPageSize());
    }

    @Test
    void clampsInvalidPageAndPageSize() {
        when(userInfoRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user)));

        service.getUsers(-1, 0, null, null, UserInfo.STATUS_DISABLED);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userInfoRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(1, pageable.getValue().getPageSize());
    }

    @Test
    void overviewAggregatesUserCounts() {
        when(userInfoRepository.count(any(Specification.class))).thenReturn(3L);
        when(userInfoRepository.count()).thenReturn(10L);

        Map<String, Object> overview = service.getOverview();

        assertEquals(10L, overview.get("userCount"));
        assertEquals(3L, overview.get("newUsersToday"));
        assertEquals(3L, overview.get("activeUsersToday"));
        assertEquals(3L, overview.get("disabledUsers"));
    }

    @Test
    void updateUserRoleHandlesMissingUserAndKeepsRoleWhenNull() {
        when(userInfoRepository.findById(404)).thenReturn(Optional.empty());

        assertFalse(service.updateUserRole(404, "admin"));
        assertTrue(service.updateUserRole(9, null));
        assertEquals("user", user.getRole());
    }

    @Test
    void updateUserStatusValidatesInputTargetAndReEnablesAdmin() {
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.updateUserStatus(9, null)).getCode());
        when(userInfoRepository.findById(404)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class,
                () -> service.updateUserStatus(404, UserInfo.STATUS_ACTIVE)).getCode());

        user.setRole("admin");
        user.setStatus(UserInfo.STATUS_DISABLED);
        service.updateUserStatus(9, UserInfo.STATUS_ACTIVE);
        assertEquals(UserInfo.STATUS_ACTIVE, user.getStatus());
    }

    @Test
    void updateUserProfileValidatesLengthsAndAllowsPartialUpdate() {
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.updateUserProfile(9, "x".repeat(51), null)).getCode());
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.updateUserProfile(9, null, "s".repeat(201))).getCode());

        service.updateUserProfile(9, null, null);

        assertEquals("old", user.getNickname());
        verify(userInfoRepository).save(user);
    }

    @Test
    void adminListQueriesReturnPagedItems() {
        when(friendRelationRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(userAppConfigRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(userDailyStatsRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(userInfoSnapshotRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertTrue(service.getFriendRelations(1, 10, 3, 5, 1).containsKey("items"));
        assertTrue(service.getUserAppConfigs(1, 10, 3).containsKey("items"));
        assertTrue(service.getUserDailyStats(1, 10, 3).containsKey("items"));
        assertTrue(service.getUserInfoSnapshots(1, 10, 3).containsKey("items"));
    }
}
