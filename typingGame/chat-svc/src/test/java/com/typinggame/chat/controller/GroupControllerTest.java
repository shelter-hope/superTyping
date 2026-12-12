package com.typinggame.chat.controller;

import com.typinggame.chat.dto.CreateGroupRequest;
import com.typinggame.chat.dto.GroupAnnouncementRequest;
import com.typinggame.chat.dto.GroupMemberOpRequest;
import com.typinggame.chat.dto.InviteGroupRequest;
import com.typinggame.chat.service.application.GroupService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 群组 API 入参透传：创建/邀请/移除/退出/解散/公告/禁言按认证用户身份下传服务层。
 */
class GroupControllerTest {

    private GroupService groupService;
    private GroupController controller;

    @BeforeEach
    void setUp() {
        groupService = mock(GroupService.class);
        controller = new GroupController(groupService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createAndInvitePassMemberIds() {
        CreateGroupRequest create = new CreateGroupRequest();
        create.setName("team");
        create.setMemberIds(List.of(2, 3));
        controller.create(create);
        verify(groupService).createGroup(7, "team", List.of(2, 3));

        InviteGroupRequest invite = new InviteGroupRequest();
        invite.setMemberIds(List.of(4, 5));
        controller.invite(10, invite);
        verify(groupService).invite(7, 10, List.of(4, 5));
    }

    @Test
    void queryAndMemberOperationsDelegate() {
        controller.myGroups();
        verify(groupService).getMyGroups(7);
        controller.members(10);
        verify(groupService).getMembers(7, 10);

        controller.removeMember(10, 2);
        verify(groupService).removeMember(7, 10, 2);
        assertTrue(controller.quit(10).getBody().getData());
        verify(groupService).quit(7, 10);
        assertTrue(controller.disband(10).getBody().getData());
        verify(groupService).disband(7, 10);
    }

    @Test
    void announcementAndMuteDefaultSemantics() {
        GroupAnnouncementRequest request = new GroupAnnouncementRequest();
        request.setAnnouncement("notice");
        controller.setAnnouncement(10, request);
        verify(groupService).setAnnouncement(7, 10, "notice");

        controller.setMemberMute(10, 2, null);
        verify(groupService).setMemberMute(7, 10, 2, true);

        GroupMemberOpRequest unmute = new GroupMemberOpRequest();
        unmute.setMuted(false);
        controller.setMemberMute(10, 2, unmute);
        verify(groupService).setMemberMute(7, 10, 2, false);
    }
}
