package com.typinggame.chat.controller;

import com.typinggame.chat.dto.CreateGroupRequest;
import com.typinggame.chat.dto.GroupAnnouncementRequest;
import com.typinggame.chat.dto.GroupDTO;
import com.typinggame.chat.dto.GroupMemberDTO;
import com.typinggame.chat.dto.GroupMemberOpRequest;
import com.typinggame.chat.dto.InviteGroupRequest;
import com.typinggame.chat.service.application.GroupService;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 群聊公开 API：建群/我的群/成员列表/邀请/移除/退群/解散/公告/禁言。
 * 操作者身份取自认证上下文；群主权限与成员校验在 GroupService 内完成，
 * IllegalArgumentException 由全局异常处理器统一转 400。
 */
@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {

    private final GroupService groupService;

    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    /** 建群：创建者为群主，memberIds 为初始成员（不含本人）。 */
    @PostMapping
    public ResponseEntity<ResultMessage<GroupDTO>> create(@Valid @RequestBody CreateGroupRequest request) {
        return ResponseEntity.ok(ResultMessage.success(
                groupService.createGroup(getCurrentUserId(), request.getName(), request.getMemberIds())));
    }

    @GetMapping("/my")
    public ResponseEntity<ResultMessage<List<GroupDTO>>> myGroups() {
        return ResponseEntity.ok(ResultMessage.success(groupService.getMyGroups(getCurrentUserId())));
    }

    /** 成员列表（仅群成员可见）。 */
    @GetMapping("/{groupId}/members")
    public ResponseEntity<ResultMessage<List<GroupMemberDTO>>> members(@PathVariable Integer groupId) {
        return ResponseEntity.ok(ResultMessage.success(groupService.getMembers(getCurrentUserId(), groupId)));
    }

    /** 邀请入群：任意在群成员可邀请。 */
    @PostMapping("/{groupId}/members")
    public ResponseEntity<ResultMessage<GroupDTO>> invite(@PathVariable Integer groupId,
                                                          @Valid @RequestBody InviteGroupRequest request) {
        return ResponseEntity.ok(ResultMessage.success(
                groupService.invite(getCurrentUserId(), groupId, request.getMemberIds())));
    }

    /** 群主移除成员。 */
    @DeleteMapping("/{groupId}/members/{targetUserId}")
    public ResponseEntity<ResultMessage<Boolean>> removeMember(@PathVariable Integer groupId,
                                                               @PathVariable Integer targetUserId) {
        groupService.removeMember(getCurrentUserId(), groupId, targetUserId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    /** 普通成员退群（群主须走解散）。 */
    @PostMapping("/{groupId}/quit")
    public ResponseEntity<ResultMessage<Boolean>> quit(@PathVariable Integer groupId) {
        groupService.quit(getCurrentUserId(), groupId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    /** 群主解散群聊。 */
    @DeleteMapping("/{groupId}")
    public ResponseEntity<ResultMessage<Boolean>> disband(@PathVariable Integer groupId) {
        groupService.disband(getCurrentUserId(), groupId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    /** 群主更新群公告。 */
    @PutMapping("/{groupId}/announcement")
    public ResponseEntity<ResultMessage<GroupDTO>> setAnnouncement(@PathVariable Integer groupId,
                                                                   @Valid @RequestBody GroupAnnouncementRequest request) {
        return ResponseEntity.ok(ResultMessage.success(
                groupService.setAnnouncement(getCurrentUserId(), groupId, request.getAnnouncement())));
    }

    /** 群主禁言/解禁成员；muted 缺省视为禁言。 */
    @PatchMapping("/{groupId}/members/{targetUserId}/mute")
    public ResponseEntity<ResultMessage<Boolean>> setMemberMute(@PathVariable Integer groupId,
                                                                @PathVariable Integer targetUserId,
                                                                @RequestBody GroupMemberOpRequest request) {
        boolean muted = request == null || request.getMuted() == null || request.getMuted();
        groupService.setMemberMute(getCurrentUserId(), groupId, targetUserId, muted);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
