package com.typinggame.chat.service.application;

import com.typinggame.chat.dto.GroupDTO;
import com.typinggame.chat.dto.GroupMemberDTO;
import com.typinggame.chat.entity.ChatGroup;
import com.typinggame.chat.entity.ChatGroupMember;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.ChatGroupMemberRepository;
import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.common.im.ImContracts;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** GroupService 单测：权限（群主判定）、边界（人数/名称/公告长度）与成员变更的一致性。 */
@ExtendWith(MockitoExtension.class)
class GroupServiceTest {

    private static final int OWNER = 3;
    private static final int GROUP_ID = 100;

    @Mock private ChatGroupRepository chatGroupRepository;
    @Mock private ChatGroupMemberRepository chatGroupMemberRepository;
    @Mock private UserConversationRepository userConversationRepository;
    @Mock private UserProfileClient userProfileClient;
    @Mock private ImEventBus imEventBus;

    private GroupService service;

    @BeforeEach
    void setUp() {
        service = new GroupService(chatGroupRepository, chatGroupMemberRepository,
                userConversationRepository, new ConversationSupport(userConversationRepository),
                userProfileClient, imEventBus);
    }

    @Test
    void createGroupWritesMemberAndConversationRowsAndBroadcasts() {
        stubGroupSave();
        stubProfiles(OWNER, 5, 7);
        when(userConversationRepository.findByUserIdAndGroupId(any(), eq(GROUP_ID)))
                .thenReturn(Optional.empty());
        when(userConversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        GroupDTO dto = service.createGroup(OWNER, "测试群", List.of(5, 7));

        assertEquals(GROUP_ID, dto.getId());
        assertEquals(3, dto.getMemberCount());
        verify(chatGroupMemberRepository).saveAll(any());
        // 每个成员（含群主）各建一条群会话行
        verify(userConversationRepository, times(3)).save(any(UserConversation.class));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Integer>> targets = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(imEventBus).publish(targets.capture(), payload.capture());
        assertEquals(List.of(OWNER, 5, 7), targets.getValue());
        assertEquals(ImContracts.TYPE_GROUP_SYNC, payload.getValue().get("type"));
    }

    @Test
    void createGroupRejectsInvalidNameAndOversizedRoster() {
        assertThrows(IllegalArgumentException.class, () -> service.createGroup(OWNER, "  ", List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.createGroup(OWNER, "a".repeat(51), List.of()));
        List<Integer> many = new ArrayList<>();
        for (int i = 1; i <= 51; i++) {
            many.add(i);
        }
        // 含群主共 52 人，超上限且在用户存在性校验之前拦截
        assertThrows(IllegalArgumentException.class, () -> service.createGroup(OWNER, "大群", many));
        verify(chatGroupRepository, never()).save(any());
    }

    @Test
    void createGroupRejectsUnknownUser() {
        stubProfiles(OWNER, 5);

        assertThrows(IllegalArgumentException.class, () -> service.createGroup(OWNER, "群", List.of(5, 99)));
        verify(chatGroupRepository, never()).save(any());
    }

    @Test
    void inviteRequiresMembershipAndRejectsAllExisting() {
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 5))
                .thenReturn(Optional.of(member(5, ChatGroupMember.ROLE_MEMBER)));
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(List.of(
                member(OWNER, ChatGroupMember.ROLE_OWNER), member(5, ChatGroupMember.ROLE_MEMBER)));

        // 邀请对象全部已在群内 → 拒绝
        assertThrows(IllegalArgumentException.class, () -> service.invite(5, GROUP_ID, List.of(5)));
        verify(chatGroupMemberRepository, never()).saveAll(any());

        // 邀请新成员成功
        stubProfiles(7);
        when(userConversationRepository.findByUserIdAndGroupId(7, GROUP_ID)).thenReturn(Optional.empty());
        when(userConversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        GroupDTO dto = service.invite(5, GROUP_ID, List.of(7));

        assertEquals(3, dto.getMemberCount());
        verify(chatGroupMemberRepository).saveAll(any());
        verify(imEventBus).publish(any(), any());
    }

    @Test
    void removeMemberRequiresOwner() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));

        assertThrows(IllegalArgumentException.class, () -> service.removeMember(5, GROUP_ID, 7));
        verify(chatGroupMemberRepository, never()).delete(any());
    }

    @Test
    void ownerRemovesMemberAndDropsConversationRow() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        ChatGroupMember target = member(7, ChatGroupMember.ROLE_MEMBER);
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 7)).thenReturn(Optional.of(target));
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(List.of(
                member(OWNER, ChatGroupMember.ROLE_OWNER), member(5, ChatGroupMember.ROLE_MEMBER)));
        UserConversation conversationRow = new UserConversation();
        when(userConversationRepository.findByUserIdAndGroupId(7, GROUP_ID))
                .thenReturn(Optional.of(conversationRow));

        service.removeMember(OWNER, GROUP_ID, 7);

        verify(chatGroupMemberRepository).delete(target);
        verify(userConversationRepository).delete(conversationRow);
        verify(imEventBus).publish(any(), any());
    }

    @Test
    void ownerCannotQuitMustDisband() {
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, OWNER))
                .thenReturn(Optional.of(member(OWNER, ChatGroupMember.ROLE_OWNER)));

        assertThrows(IllegalArgumentException.class, () -> service.quit(OWNER, GROUP_ID));
        verify(chatGroupMemberRepository, never()).delete(any());
    }

    @Test
    void memberQuitDropsConversationRow() {
        ChatGroupMember memberRow = member(5, ChatGroupMember.ROLE_MEMBER);
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 5)).thenReturn(Optional.of(memberRow));
        when(chatGroupMemberRepository.findByGroupIdIn(any()))
                .thenReturn(List.of(member(OWNER, ChatGroupMember.ROLE_OWNER)));
        UserConversation row = new UserConversation();
        when(userConversationRepository.findByUserIdAndGroupId(5, GROUP_ID)).thenReturn(Optional.of(row));

        service.quit(5, GROUP_ID);

        verify(chatGroupMemberRepository).delete(memberRow);
        verify(userConversationRepository).delete(row);
    }

    @Test
    void disbandRequiresOwnerAndClearsEverything() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        List<UserConversation> rows = List.of(new UserConversation(), new UserConversation());
        when(userConversationRepository.findByGroupId(GROUP_ID)).thenReturn(rows);
        when(chatGroupMemberRepository.findByGroupIdIn(any()))
                .thenReturn(List.of(member(OWNER, ChatGroupMember.ROLE_OWNER)));

        service.disband(OWNER, GROUP_ID);

        verify(userConversationRepository).deleteAll(rows);
        verify(chatGroupRepository).delete(any(ChatGroup.class));
    }

    @Test
    void announcementRequiresOwnerAndLimitsLength() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        assertThrows(IllegalArgumentException.class, () -> service.setAnnouncement(5, GROUP_ID, "hi"));
        assertThrows(IllegalArgumentException.class, () -> service.setAnnouncement(OWNER, GROUP_ID, "a".repeat(501)));

        when(chatGroupMemberRepository.findByGroupIdIn(any()))
                .thenReturn(List.of(member(OWNER, ChatGroupMember.ROLE_OWNER)));
        when(chatGroupMemberRepository.countByGroupId(GROUP_ID)).thenReturn(1L);
        GroupDTO dto = service.setAnnouncement(OWNER, GROUP_ID, "新公告");

        assertEquals("新公告", dto.getAnnouncement());
        verify(chatGroupRepository).save(any(ChatGroup.class));
    }

    @Test
    void muteRulesAndCanSendGuard() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        ChatGroupMember ownerRow = member(OWNER, ChatGroupMember.ROLE_OWNER);
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, OWNER)).thenReturn(Optional.of(ownerRow));

        // 不能禁言群主本人
        assertThrows(IllegalArgumentException.class, () -> service.setMemberMute(OWNER, GROUP_ID, OWNER, true));

        ChatGroupMember normal = member(7, ChatGroupMember.ROLE_MEMBER);
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 7)).thenReturn(Optional.of(normal));
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(List.of(ownerRow, normal));

        service.setMemberMute(OWNER, GROUP_ID, 7, true);

        assertTrue(normal.getIsMuted());
        verify(chatGroupMemberRepository).save(normal);

        // 被禁言者发言被拒，群主可发言
        normal.setIsMuted(true);
        assertThrows(IllegalArgumentException.class, () -> service.assertCanSend(7, GROUP_ID));
        assertSame(ownerRow, service.assertCanSend(OWNER, GROUP_ID));
    }

    @Test
    void createGroupHandlesNullNameInvalidIdsAndNullRoster() {
        // 名称为 null 视同空串，直接拒绝
        assertThrows(IllegalArgumentException.class, () -> service.createGroup(OWNER, null, List.of()));

        stubGroupSave();
        stubProfiles(OWNER, 5);
        when(userConversationRepository.findByUserIdAndGroupId(any(), eq(GROUP_ID)))
                .thenReturn(Optional.empty());
        when(userConversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // null/非正数成员被过滤，只剩群主与 5
        GroupDTO filtered = service.createGroup(OWNER, "过滤群", Arrays.asList(null, 0, 5));
        assertEquals(2, filtered.getMemberCount());

        // 成员列表为 null 时只把群主入群
        GroupDTO single = service.createGroup(OWNER, "单人群", null);
        assertEquals(1, single.getMemberCount());
    }

    @Test
    void inviteRejectsNullRosterAndOversizedResult() {
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 5))
                .thenReturn(Optional.of(member(5, ChatGroupMember.ROLE_MEMBER)));
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));

        // memberIds 为 null 时等同于没有可邀请对象
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(List.of(
                member(OWNER, ChatGroupMember.ROLE_OWNER), member(5, ChatGroupMember.ROLE_MEMBER)));
        assertThrows(IllegalArgumentException.class, () -> service.invite(5, GROUP_ID, null));

        // 已有 50 人时再加 1 人超上限，在用户存在性校验前拦截
        List<ChatGroupMember> roster = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            roster.add(member(i, i == OWNER ? ChatGroupMember.ROLE_OWNER : ChatGroupMember.ROLE_MEMBER));
        }
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(roster);
        assertThrows(IllegalArgumentException.class, () -> service.invite(5, GROUP_ID, List.of(51)));
        verify(chatGroupMemberRepository, never()).saveAll(any());
    }

    @Test
    void removeMemberRejectsSelfAndNullTarget() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));

        assertThrows(IllegalArgumentException.class, () -> service.removeMember(OWNER, GROUP_ID, OWNER));
        assertThrows(IllegalArgumentException.class, () -> service.removeMember(OWNER, GROUP_ID, null));
        verify(chatGroupMemberRepository, never()).delete(any());
    }

    @Test
    void disbandRejectsNonOwner() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));

        assertThrows(IllegalArgumentException.class, () -> service.disband(5, GROUP_ID));
        verify(chatGroupRepository, never()).delete(any());
    }

    @Test
    void announcementAcceptsNullAsEmpty() {
        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group()));
        when(chatGroupMemberRepository.findByGroupIdIn(any()))
                .thenReturn(List.of(member(OWNER, ChatGroupMember.ROLE_OWNER)));
        when(chatGroupMemberRepository.countByGroupId(GROUP_ID)).thenReturn(1L);

        GroupDTO dto = service.setAnnouncement(OWNER, GROUP_ID, null);

        assertEquals("", dto.getAnnouncement());
    }

    @Test
    void getMyGroupsReturnsEmptyAndFiltersMissingGroups() {
        when(chatGroupMemberRepository.findByUserId(OWNER)).thenReturn(List.of());
        assertEquals(List.of(), service.getMyGroups(OWNER));

        ChatGroupMember inGroup = member(OWNER, ChatGroupMember.ROLE_OWNER);
        ChatGroupMember orphan = member(OWNER, ChatGroupMember.ROLE_MEMBER);
        orphan.setGroupId(999);
        when(chatGroupMemberRepository.findByUserId(OWNER)).thenReturn(List.of(inGroup, orphan));
        when(chatGroupRepository.findAllById(List.of(GROUP_ID, 999))).thenReturn(List.of(group()));
        ChatGroupMemberRepository.GroupCountProjection projection =
                mock(ChatGroupMemberRepository.GroupCountProjection.class);
        when(projection.getGroupId()).thenReturn(GROUP_ID);
        when(projection.getTotal()).thenReturn(3L);
        when(chatGroupMemberRepository.countByGroupIdIn(List.of(GROUP_ID, 999)))
                .thenReturn(List.of(projection));

        List<GroupDTO> groups = service.getMyGroups(OWNER);

        assertEquals(1, groups.size());
        assertEquals(GROUP_ID, groups.get(0).getId());
        assertEquals(3, groups.get(0).getMemberCount());
    }

    @Test
    void getMembersFillsProfilesAndDefaultsMissingOnes() {
        ChatGroupMember ownerRow = member(OWNER, ChatGroupMember.ROLE_OWNER);
        ChatGroupMember normal = member(7, ChatGroupMember.ROLE_MEMBER);
        normal.setIsMuted(true);
        normal.setJoinTime(LocalDateTime.of(2026, 1, 2, 3, 4));
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, OWNER))
                .thenReturn(Optional.of(ownerRow));
        when(chatGroupMemberRepository.findByGroupIdOrderByRoleAscJoinTimeAsc(GROUP_ID))
                .thenReturn(List.of(ownerRow, normal));
        UserProfileDTO profile = new UserProfileDTO();
        profile.setNickname("小七");
        profile.setUsername("seven");
        profile.setAvatar("seven.png");
        when(userProfileClient.fetchProfiles(anyCollection())).thenReturn(Map.of(7, profile));

        List<GroupMemberDTO> members = service.getMembers(OWNER, GROUP_ID);

        assertEquals(2, members.size());
        GroupMemberDTO memberSeven = members.get(1);
        assertEquals("小七", memberSeven.getNickname());
        assertEquals("seven", memberSeven.getUsername());
        assertEquals("seven.png", memberSeven.getAvatar());
        assertTrue(memberSeven.getMuted());
        // 资料缺失的成员保留 null，不抛 NPE
        assertEquals(null, members.get(0).getNickname());
    }

    @Test
    void membershipAndGroupLookupsSurfaceBusinessErrors() {
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 99)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.assertMember(99, GROUP_ID));

        when(chatGroupRepository.findById(GROUP_ID)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.removeMember(OWNER, GROUP_ID, 7));
    }

    @Test
    void quitWithEmptyRosterSkipsBroadcast() {
        when(chatGroupMemberRepository.findByGroupIdAndUserId(GROUP_ID, 5))
                .thenReturn(Optional.of(member(5, ChatGroupMember.ROLE_MEMBER)));
        when(chatGroupMemberRepository.findByGroupIdIn(any())).thenReturn(List.of());
        when(userConversationRepository.findByUserIdAndGroupId(5, GROUP_ID)).thenReturn(Optional.empty());

        service.quit(5, GROUP_ID);

        verify(imEventBus, never()).publish(any(), any());
    }

    private void stubGroupSave() {
        when(chatGroupRepository.save(any())).thenAnswer(inv -> {
            ChatGroup group = inv.getArgument(0);
            group.setId(GROUP_ID);
            return group;
        });
    }

    private void stubProfiles(Integer... userIds) {
        Map<Integer, UserProfileDTO> profiles = new HashMap<>();
        for (Integer id : userIds) {
            profiles.put(id, new UserProfileDTO());
        }
        when(userProfileClient.fetchProfiles(anyCollection())).thenReturn(profiles);
    }

    private static ChatGroup group() {
        ChatGroup group = new ChatGroup();
        group.setId(GROUP_ID);
        group.setName("测试群");
        group.setOwnerId(OWNER);
        group.setAnnouncement("");
        return group;
    }

    private static ChatGroupMember member(int userId, int role) {
        ChatGroupMember member = new ChatGroupMember();
        member.setGroupId(GROUP_ID);
        member.setUserId(userId);
        member.setRole(role);
        return member;
    }
}
