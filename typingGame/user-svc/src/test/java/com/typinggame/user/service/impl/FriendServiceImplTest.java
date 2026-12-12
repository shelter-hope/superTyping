package com.typinggame.user.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.im.PresenceKeys;
import com.typinggame.dto.friend.FriendRequestDTO;
import com.typinggame.dto.friend.FriendResponseDTO;
import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.enums.NotificationType;
import com.typinggame.user.entity.FriendRelation;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.enums.FriendRelationStatus;
import com.typinggame.user.support.client.NotificationClient;
import com.typinggame.user.support.im.FriendEventPublisher;
import com.typinggame.user.repository.FriendRelationRepository;
import com.typinggame.user.repository.UserInfoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FriendServiceImplTest {

    @Mock private FriendRelationRepository friendRelationRepository;
    @Mock private UserInfoRepository userInfoRepository;
    @Mock private FriendEventPublisher friendEventPublisher;
    @Mock private NotificationClient notificationClient;
    @Mock private StringRedisTemplate redisTemplate;
    @InjectMocks private FriendServiceImpl service;

    @Test
    void storesApplyMessage() {
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));
        when(userInfoRepository.findById(3)).thenReturn(Optional.of(user(3, "ann")));
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.empty());
        when(friendRelationRepository.save(any())).thenAnswer(invocation -> {
            FriendRelation relation = invocation.getArgument(0);
            relation.setId(8);
            return relation;
        });

        FriendRequestDTO dto = service.sendFriendRequest(3, 5, "  一起练打字  ");

        ArgumentCaptor<FriendRelation> saved = ArgumentCaptor.forClass(FriendRelation.class);
        verify(friendRelationRepository).save(saved.capture());
        assertEquals("一起练打字", saved.getValue().getApplyMessage());
        assertEquals("一起练打字", dto.getApplyMessage());
        assertEquals(FriendRelationStatus.PENDING.getCode(), saved.getValue().getRelationStatus());

        ArgumentCaptor<NotificationPublishDTO> notification = ArgumentCaptor.forClass(NotificationPublishDTO.class);
        verify(notificationClient).publish(notification.capture());
        assertEquals(List.of(5), notification.getValue().getUserIds());
        assertEquals(NotificationType.FRIEND_REQUEST.getCode(), notification.getValue().getNotificationType());
        assertEquals(8, notification.getValue().getBusinessId());
        assertTrue(notification.getValue().getContent().contains("一起练打字"));
    }

    @Test
    void onlyReceiverCanAccept() {
        FriendRelation relation = pending();
        when(friendRelationRepository.findById(8)).thenReturn(Optional.of(relation));

        BusinessException error = assertThrows(BusinessException.class, () -> service.acceptFriendRequest(3, 8));

        assertEquals(403, error.getCode());
        assertEquals(FriendRelationStatus.PENDING.getCode(), relation.getRelationStatus());
    }

    @Test
    void blockRemovesAcceptedRelationAndOnlyBlockerCanUndo() {
        FriendRelation relation = new FriendRelation();
        relation.setUserId(3);
        relation.setFriendUserId(5);
        relation.setRelationStatus(FriendRelationStatus.FRIEND.getCode());
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.of(relation));
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(5, 3, 3, 5))
                .thenReturn(Optional.of(relation));

        service.blockFriend(3, 5);

        assertEquals(FriendRelationStatus.BLOCKED.getCode(), relation.getRelationStatus());
        assertEquals(3, relation.getBlockedBy());
        BusinessException error = assertThrows(BusinessException.class, () -> service.unblockFriend(5, 3));
        assertEquals(403, error.getCode());
        assertEquals(FriendRelationStatus.BLOCKED.getCode(), relation.getRelationStatus());

        service.unblockFriend(3, 5);

        assertEquals(FriendRelationStatus.FRIEND.getCode(), relation.getRelationStatus());
        assertNull(relation.getBlockedBy());
    }

    @Test
    void friendListReadsPresenceKey() {
        FriendRelation relation = new FriendRelation();
        relation.setUserId(3);
        relation.setFriendUserId(5);
        relation.setRelationStatus(FriendRelationStatus.FRIEND.getCode());
        when(friendRelationRepository.findInvolving(3, FriendRelationStatus.FRIEND.getCode())).thenReturn(List.of(relation));
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));
        when(redisTemplate.hasKey(PresenceKeys.online(5))).thenReturn(true);

        List<FriendResponseDTO> friends = service.getFriendList(3);

        assertEquals(1, friends.size());
        assertTrue(friends.get(0).getIsOnline());
    }

    @Test
    void searchUsersIgnoresBlankKeywordAndFiltersSelf() {
        assertEquals(List.of(), service.searchUsers(3, "   "));

        UserInfo self = user(3, "ann");
        UserInfo other = user(5, "bob");
        other.setSignature("签名");
        when(userInfoRepository.findByUsernameContainingOrNicknameContaining(
                org.mockito.ArgumentMatchers.eq("ann"), org.mockito.ArgumentMatchers.eq("ann"),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(self, other)));

        List<FriendResponseDTO> found = service.searchUsers(3, " ann ");

        assertEquals(1, found.size());
        assertEquals(5, found.get(0).getUserId());
        assertEquals("签名", found.get(0).getBio());
        assertFalse(found.get(0).getIsOnline());
        assertNull(found.get(0).getLastActiveTime());
    }

    @Test
    void sendFriendRequestRejectsSelfAndUnknownReceiver() {
        BusinessException self = assertThrows(BusinessException.class, () -> service.sendFriendRequest(3, 3, null));
        assertEquals("不能添加自己", self.getMessage());

        when(userInfoRepository.findById(5)).thenReturn(Optional.empty());
        BusinessException missing = assertThrows(BusinessException.class, () -> service.sendFriendRequest(3, 5, null));
        assertEquals(404, missing.getCode());
    }

    @Test
    void sendFriendRequestRejectsOverlongApplyMessage() {
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, "x".repeat(201)));

        assertEquals(400, error.getCode());
        assertEquals("附言不能超过 200 字", error.getMessage());
        verify(friendRelationRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void sendFriendRequestResubmitsAfterRejection() {
        FriendRelation rejected = relation(8, 5, 3, FriendRelationStatus.REJECTED.getCode());
        rejected.setBlockedBy(5);
        rejected.setAgreeTime(java.time.LocalDateTime.now());
        UserInfo receiver = user(5, "bob");
        UserInfo sender = user(3, "ann");
        sender.setNickname("小安");
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(receiver));
        when(userInfoRepository.findById(3)).thenReturn(Optional.of(sender));
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.of(rejected));
        when(friendRelationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        FriendRequestDTO dto = service.sendFriendRequest(3, 5, null);

        assertEquals(FriendRelationStatus.PENDING.getCode(), rejected.getRelationStatus());
        assertEquals(3, rejected.getUserId());
        assertEquals(5, rejected.getFriendUserId());
        assertNull(rejected.getBlockedBy());
        assertNull(rejected.getAgreeTime());
        assertEquals(8, dto.getId());

        ArgumentCaptor<NotificationPublishDTO> notification = ArgumentCaptor.forClass(NotificationPublishDTO.class);
        verify(notificationClient).publish(notification.capture());
        assertTrue(notification.getValue().getContent().contains("小安"));
        assertTrue(notification.getValue().getContent().contains("请求添加你为好友"));
    }

    @Test
    void sendFriendRequestRejectsPendingFriendAndUnknownStates() {
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));
        FriendRelation mine = relation(8, 3, 5, FriendRelationStatus.PENDING.getCode());
        FriendRelation inverted = relation(8, 5, 3, FriendRelationStatus.PENDING.getCode());
        FriendRelation friend = relation(8, 3, 5, FriendRelationStatus.FRIEND.getCode());
        FriendRelation blocked = relation(8, 3, 5, FriendRelationStatus.BLOCKED.getCode());
        FriendRelation unknown = relation(8, 3, 5, null);
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.of(mine), Optional.of(inverted), Optional.of(friend),
                        Optional.of(blocked), Optional.of(unknown));

        assertEquals("已经发送过申请", assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, null)).getMessage());
        assertEquals("对方已向你发起申请", assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, null)).getMessage());
        assertEquals("你们已经是好友", assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, null)).getMessage());
        assertEquals("无法添加该用户", assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, null)).getMessage());
        assertEquals("无法添加该用户", assertThrows(BusinessException.class,
                () -> service.sendFriendRequest(3, 5, null)).getMessage());
    }

    @Test
    void acceptAndRejectUpdatePendingRelationsAndRejectReprocessing() {
        FriendRelation accepted = relation(8, 3, 5, FriendRelationStatus.PENDING.getCode());
        when(friendRelationRepository.findById(8)).thenReturn(Optional.of(accepted));
        when(friendRelationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(service.acceptFriendRequest(5, 8));
        assertEquals(FriendRelationStatus.FRIEND.getCode(), accepted.getRelationStatus());
        assertNotNull(accepted.getAgreeTime());
        assertEquals("申请已处理", assertThrows(BusinessException.class,
                () -> service.acceptFriendRequest(5, 8)).getMessage());

        FriendRelation rejected = relation(9, 3, 5, FriendRelationStatus.PENDING.getCode());
        when(friendRelationRepository.findById(9)).thenReturn(Optional.of(rejected));
        assertTrue(service.rejectFriendRequest(5, 9));
        assertEquals(FriendRelationStatus.REJECTED.getCode(), rejected.getRelationStatus());

        when(friendRelationRepository.findById(99)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class,
                () -> service.rejectFriendRequest(5, 99)).getCode());
    }

    @Test
    void deleteFriendReportsWhetherRelationExisted() {
        FriendRelation relation = relation(8, 3, 5, FriendRelationStatus.FRIEND.getCode());
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.of(relation));
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 6, 6, 3))
                .thenReturn(Optional.empty());

        assertTrue(service.deleteFriend(3, 5));
        verify(friendRelationRepository).delete(relation);
        assertFalse(service.deleteFriend(3, 6));
    }

    @Test
    void blockRejectsMissingNonFriendAndOtherBlocker() {
        FriendRelation pending = relation(8, 3, 5, FriendRelationStatus.PENDING.getCode());
        FriendRelation blockedByOther = relation(8, 3, 5, FriendRelationStatus.BLOCKED.getCode());
        blockedByOther.setBlockedBy(5);
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.empty(), Optional.of(pending), Optional.of(blockedByOther));

        assertEquals("只能拉黑好友", assertThrows(BusinessException.class,
                () -> service.blockFriend(3, 5)).getMessage());
        assertEquals("只能拉黑好友", assertThrows(BusinessException.class,
                () -> service.blockFriend(3, 5)).getMessage());
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.blockFriend(3, 5)).getCode());
    }

    @Test
    void blockBySameBlockerIsIdempotent() {
        FriendRelation blocked = relation(8, 3, 5, FriendRelationStatus.BLOCKED.getCode());
        blocked.setBlockedBy(3);
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.of(blocked));

        service.blockFriend(3, 5);

        verify(friendRelationRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void unblockRejectsMissingAndNotBlockedRelations() {
        FriendRelation friend = relation(8, 3, 5, FriendRelationStatus.FRIEND.getCode());
        when(friendRelationRepository.findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(3, 5, 5, 3))
                .thenReturn(Optional.empty(), Optional.of(friend));

        assertEquals(404, assertThrows(BusinessException.class,
                () -> service.unblockFriend(3, 5)).getCode());
        assertEquals("当前没有拉黑", assertThrows(BusinessException.class,
                () -> service.unblockFriend(3, 5)).getMessage());
    }

    @Test
    void blockedListReturnsOnlyRelationsBlockedByCaller() {
        FriendRelation mine = relation(8, 3, 5, FriendRelationStatus.BLOCKED.getCode());
        mine.setBlockedBy(3);
        FriendRelation theirs = relation(9, 5, 3, FriendRelationStatus.BLOCKED.getCode());
        theirs.setBlockedBy(5);
        when(friendRelationRepository.findInvolving(3, FriendRelationStatus.BLOCKED.getCode()))
                .thenReturn(List.of(mine, theirs));
        UserInfo bob = user(5, "bob");
        bob.setUpdateTime(new java.util.Date());
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(bob));

        List<FriendResponseDTO> blocked = service.getBlockedList(3);

        assertEquals(1, blocked.size());
        assertNotNull(blocked.get(0).getLastActiveTime());
    }

    @Test
    void friendRequestsSkipRelationsWithMissingUsersAndTolerateUnknownStatus() {
        FriendRelation first = relation(8, 3, 5, 99);
        first.setCreateTime(java.time.LocalDateTime.of(2026, 12, 1, 9, 0));
        FriendRelation second = relation(9, 4, 5, FriendRelationStatus.PENDING.getCode());
        when(friendRelationRepository.findByFriendUserIdAndRelationStatus(5, FriendRelationStatus.PENDING.getCode()))
                .thenReturn(List.of(first, second));
        when(userInfoRepository.findById(3)).thenReturn(Optional.of(user(3, "ann")));
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));
        when(userInfoRepository.findById(4)).thenReturn(Optional.empty());

        List<FriendRequestDTO> requests = service.getFriendRequests(5);

        assertEquals(1, requests.size());
        assertEquals(8, requests.get(0).getId());
        assertEquals("", requests.get(0).getStatus());
        assertEquals(first.getCreateTime(), requests.get(0).getSendTime());
    }

    @Test
    void friendListSkipsMissingProfilesAndPresenceFailures() {
        FriendRelation first = relation(8, 3, 5, FriendRelationStatus.FRIEND.getCode());
        FriendRelation second = relation(9, 6, 3, FriendRelationStatus.FRIEND.getCode());
        when(friendRelationRepository.findInvolving(3, FriendRelationStatus.FRIEND.getCode()))
                .thenReturn(List.of(first, second));
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(user(5, "bob")));
        when(userInfoRepository.findById(6)).thenReturn(Optional.empty());
        when(redisTemplate.hasKey(PresenceKeys.online(5))).thenThrow(new IllegalStateException("redis down"));

        List<FriendResponseDTO> friends = service.getFriendList(3);

        assertEquals(1, friends.size());
        assertFalse(friends.get(0).getIsOnline());
    }

    private static FriendRelation relation(Integer id, Integer userId, Integer friendUserId, Integer status) {
        FriendRelation relation = new FriendRelation();
        relation.setId(id);
        relation.setUserId(userId);
        relation.setFriendUserId(friendUserId);
        relation.setRelationStatus(status);
        return relation;
    }

    private static FriendRelation pending() {
        FriendRelation relation = new FriendRelation();
        relation.setId(8);
        relation.setUserId(3);
        relation.setFriendUserId(5);
        relation.setRelationStatus(FriendRelationStatus.PENDING.getCode());
        return relation;
    }

    private static UserInfo user(int id, String name) {
        UserInfo user = new UserInfo();
        user.setUserId(id);
        user.setUsername(name);
        return user;
    }
}
