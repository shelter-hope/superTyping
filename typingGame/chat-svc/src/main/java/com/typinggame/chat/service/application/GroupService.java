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
import com.typinggame.chat.support.im.ImEventBus;
import com.typinggame.common.im.ImContracts;
import com.typinggame.dto.user.UserProfileDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 群聊领域服务：建群/邀请/移除/退群/解散/公告/禁言/查询。
 * 全部写操作以「群成员行 + 各成员群会话行」为最小一致单元，成功后经
 * ImEventBus.publish 广播 TYPE_GROUP_SYNC 让在线成员刷新群列表。
 */
@Service
public class GroupService {
    /** 群人数上限（含群主）。 */
    public static final int MAX_MEMBERS = 50;
    public static final int MAX_NAME_LENGTH = 50;
    public static final int MAX_ANNOUNCEMENT_LENGTH = 500;

    private final ChatGroupRepository chatGroupRepository;
    private final ChatGroupMemberRepository chatGroupMemberRepository;
    private final UserConversationRepository userConversationRepository;
    private final ConversationSupport conversationSupport;
    private final UserProfileClient userProfileClient;
    private final ImEventBus imEventBus;

    public GroupService(ChatGroupRepository chatGroupRepository,
                        ChatGroupMemberRepository chatGroupMemberRepository,
                        UserConversationRepository userConversationRepository,
                        ConversationSupport conversationSupport,
                        UserProfileClient userProfileClient,
                        ImEventBus imEventBus) {
        this.chatGroupRepository = chatGroupRepository;
        this.chatGroupMemberRepository = chatGroupMemberRepository;
        this.userConversationRepository = userConversationRepository;
        this.conversationSupport = conversationSupport;
        this.userProfileClient = userProfileClient;
        this.imEventBus = imEventBus;
    }

    /** 建群：创建者自动入群为群主，初始成员写入成员行与群会话行。 */
    @Transactional
    public GroupDTO createGroup(Integer ownerId, String name, List<Integer> memberIds) {
        String groupName = name == null ? "" : name.trim();
        if (groupName.isEmpty() || groupName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("群名称长度须在1-" + MAX_NAME_LENGTH + "字之间");
        }
        Set<Integer> members = new LinkedHashSet<>();
        members.add(ownerId);
        if (memberIds != null) {
            memberIds.stream().filter(id -> id != null && id > 0).forEach(members::add);
        }
        if (members.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("群人数不能超过" + MAX_MEMBERS + "人");
        }
        requireUsersExist(members);

        ChatGroup group = new ChatGroup();
        group.setName(groupName);
        group.setOwnerId(ownerId);
        group.setAnnouncement("");
        group = chatGroupRepository.save(group);

        List<ChatGroupMember> memberRows = new ArrayList<>();
        for (Integer userId : members) {
            memberRows.add(memberRow(group.getId(), userId, userId.equals(ownerId)
                    ? ChatGroupMember.ROLE_OWNER : ChatGroupMember.ROLE_MEMBER));
        }
        chatGroupMemberRepository.saveAll(memberRows);
        for (Integer userId : members) {
            conversationSupport.getOrCreateGroup(userId, group.getId());
        }
        publishGroupSync(group.getId(), members);
        return toGroupDto(group, members.size());
    }

    /** 邀请入群：任意在群成员可邀请；超过上限或已在群中的用户将被跳过校验拦截。 */
    @Transactional
    public GroupDTO invite(Integer operatorId, Integer groupId, List<Integer> memberIds) {
        assertMember(operatorId, groupId);
        ChatGroup group = requireGroup(groupId);
        Set<Integer> existing = memberIds(groupId);
        Set<Integer> invited = new LinkedHashSet<>();
        if (memberIds != null) {
            memberIds.stream().filter(id -> id != null && id > 0).forEach(invited::add);
        }
        invited.removeAll(existing);
        if (invited.isEmpty()) {
            throw new IllegalArgumentException("所选用户均已在群内");
        }
        if (existing.size() + invited.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("群人数不能超过" + MAX_MEMBERS + "人");
        }
        requireUsersExist(invited);
        List<ChatGroupMember> rows = invited.stream()
                .map(userId -> memberRow(groupId, userId, ChatGroupMember.ROLE_MEMBER))
                .toList();
        chatGroupMemberRepository.saveAll(rows);
        for (Integer userId : invited) {
            conversationSupport.getOrCreateGroup(userId, groupId);
        }
        Set<Integer> allMembers = new HashSet<>(existing);
        allMembers.addAll(invited);
        publishGroupSync(groupId, allMembers);
        return toGroupDto(group, allMembers.size());
    }

    /** 移除成员：仅群主可操作，且不能移除自己或群主。 */
    @Transactional
    public void removeMember(Integer operatorId, Integer groupId, Integer targetUserId) {
        requireOwner(operatorId, groupId);
        if (targetUserId == null || targetUserId.equals(operatorId)) {
            throw new IllegalArgumentException("不能移除自己，请使用解散群聊");
        }
        ChatGroupMember target = assertMember(targetUserId, groupId);
        dropMember(groupId, target);
        publishGroupSync(groupId, memberIds(groupId));
    }

    /** 退群：群主不能直接退群（须先解散）；普通成员退群后删除其群会话行。 */
    @Transactional
    public void quit(Integer userId, Integer groupId) {
        ChatGroupMember member = assertMember(userId, groupId);
        if (member.getRole() == ChatGroupMember.ROLE_OWNER) {
            throw new IllegalArgumentException("群主不能退群，请使用解散群聊");
        }
        dropMember(groupId, member);
        publishGroupSync(groupId, memberIds(groupId));
    }

    /** 解散群聊：仅群主可操作；成员行随群级联删除，全部成员的群会话行一并清理。 */
    @Transactional
    public void disband(Integer ownerId, Integer groupId) {
        ChatGroup group = requireGroup(groupId);
        if (!ownerId.equals(group.getOwnerId())) {
            throw new IllegalArgumentException("仅群主可以解散群聊");
        }
        Set<Integer> members = memberIds(groupId);
        publishGroupSync(groupId, members);
        deleteConversations(groupId);
        chatGroupRepository.delete(group);
    }

    /** 更新群公告：仅群主可操作。 */
    @Transactional
    public GroupDTO setAnnouncement(Integer operatorId, Integer groupId, String announcement) {
        ChatGroup group = requireOwner(operatorId, groupId);
        String value = announcement == null ? "" : announcement.trim();
        if (value.length() > MAX_ANNOUNCEMENT_LENGTH) {
            throw new IllegalArgumentException("群公告不能超过" + MAX_ANNOUNCEMENT_LENGTH + "字");
        }
        group.setAnnouncement(value);
        chatGroupRepository.save(group);
        publishGroupSync(groupId, memberIds(groupId));
        return toGroupDto(group, (int) chatGroupMemberRepository.countByGroupId(groupId));
    }

    /** 群主禁言/解禁成员；不能禁言群主本人。 */
    @Transactional
    public void setMemberMute(Integer operatorId, Integer groupId, Integer targetUserId, boolean muted) {
        requireOwner(operatorId, groupId);
        ChatGroupMember target = assertMember(targetUserId, groupId);
        if (target.getRole() == ChatGroupMember.ROLE_OWNER) {
            throw new IllegalArgumentException("不能禁言群主");
        }
        target.setIsMuted(muted);
        chatGroupMemberRepository.save(target);
        publishGroupSync(groupId, memberIds(groupId));
    }

    /** 我的群列表（含成员数）。 */
    public List<GroupDTO> getMyGroups(Integer userId) {
        List<ChatGroupMember> memberships = chatGroupMemberRepository.findByUserId(userId);
        if (memberships.isEmpty()) {
            return List.of();
        }
        List<Integer> groupIds = memberships.stream().map(ChatGroupMember::getGroupId).toList();
        Map<Integer, ChatGroup> groups = chatGroupRepository.findAllById(groupIds).stream()
                .collect(java.util.stream.Collectors.toMap(ChatGroup::getId, g -> g));
        Map<Integer, Long> counts = new HashMap<>();
        for (ChatGroupMemberRepository.GroupCountProjection row : chatGroupMemberRepository.countByGroupIdIn(groupIds)) {
            counts.put(row.getGroupId(), row.getTotal());
        }
        return memberships.stream()
                .filter(m -> groups.containsKey(m.getGroupId()))
                .map(m -> toGroupDto(groups.get(m.getGroupId()), counts.getOrDefault(m.getGroupId(), 0L).intValue()))
                .toList();
    }

    /** 群成员列表（仅群成员可见，资料经 user-svc 批量接口补齐）。 */
    public List<GroupMemberDTO> getMembers(Integer operatorId, Integer groupId) {
        assertMember(operatorId, groupId);
        List<ChatGroupMember> members = chatGroupMemberRepository.findByGroupIdOrderByRoleAscJoinTimeAsc(groupId);
        Map<Integer, UserProfileDTO> profiles = userProfileClient.fetchProfiles(
                members.stream().map(ChatGroupMember::getUserId).toList());
        return members.stream().map(member -> {
            GroupMemberDTO dto = new GroupMemberDTO();
            dto.setUserId(member.getUserId());
            dto.setRole(member.getRole());
            dto.setMuted(Boolean.TRUE.equals(member.getIsMuted()));
            dto.setJoinTime(member.getJoinTime());
            UserProfileDTO profile = profiles.get(member.getUserId());
            if (profile != null) {
                dto.setNickname(profile.getNickname());
                dto.setUsername(profile.getUsername());
                dto.setAvatar(profile.getAvatar());
            }
            return dto;
        }).toList();
    }

    /** 群发校验入口：断言发送者是普通可发言成员（群主也可发言），被禁言则拒绝。 */
    public ChatGroupMember assertCanSend(Integer senderId, Integer groupId) {
        ChatGroupMember member = assertMember(senderId, groupId);
        if (Boolean.TRUE.equals(member.getIsMuted())) {
            throw new IllegalArgumentException("你已被群主禁言");
        }
        return member;
    }

    public ChatGroupMember assertMember(Integer userId, Integer groupId) {
        return chatGroupMemberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> new IllegalArgumentException("你不在该群聊中"));
    }

    public Set<Integer> memberIds(Integer groupId) {
        return chatGroupMemberRepository.findByGroupIdIn(List.of(groupId)).stream()
                .map(ChatGroupMember::getUserId)
                .collect(java.util.stream.Collectors.toSet());
    }

    private ChatGroup requireGroup(Integer groupId) {
        return chatGroupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("群聊不存在"));
    }

    private ChatGroup requireOwner(Integer operatorId, Integer groupId) {
        ChatGroup group = requireGroup(groupId);
        if (!operatorId.equals(group.getOwnerId())) {
            throw new IllegalArgumentException("仅群主可以执行该操作");
        }
        return group;
    }

    /** 成员用户必须真实存在：走 user-svc 批量资料接口校验，拦截脏数据入群。 */
    private void requireUsersExist(Collection<Integer> userIds) {
        Map<Integer, UserProfileDTO> profiles = userProfileClient.fetchProfiles(userIds);
        for (Integer userId : userIds) {
            if (!profiles.containsKey(userId)) {
                throw new IllegalArgumentException("用户不存在：" + userId);
            }
        }
    }

    private ChatGroupMember memberRow(Integer groupId, Integer userId, int role) {
        ChatGroupMember member = new ChatGroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        member.setRole(role);
        return member;
    }

    private void dropMember(Integer groupId, ChatGroupMember member) {
        chatGroupMemberRepository.delete(member);
        userConversationRepository.findByUserIdAndGroupId(member.getUserId(), groupId)
                .ifPresent(userConversationRepository::delete);
    }

    private void deleteConversations(Integer groupId) {
        userConversationRepository.deleteAll(userConversationRepository.findByGroupId(groupId));
    }

    /** 群变更广播：负载仅含 groupId，前端收到后拉取群列表与成员。 */
    private void publishGroupSync(Integer groupId, Collection<Integer> targets) {
        if (targets.isEmpty()) {
            return;
        }
        imEventBus.publish(List.copyOf(targets), Map.of(
                "type", ImContracts.TYPE_GROUP_SYNC,
                "groupId", groupId,
                "time", LocalDateTime.now().toString()));
    }

    private GroupDTO toGroupDto(ChatGroup group, int memberCount) {
        GroupDTO dto = new GroupDTO();
        dto.setId(group.getId());
        dto.setName(group.getName());
        dto.setOwnerId(group.getOwnerId());
        dto.setAnnouncement(group.getAnnouncement());
        dto.setMemberCount(memberCount);
        dto.setCreateTime(group.getCreateTime());
        return dto;
    }
}
