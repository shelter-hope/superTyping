package com.typinggame.chat.service.application;

import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.support.im.MessagePolicy;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.dto.message.MessageDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 转发服务单测：目标二选一、可读性校验、系统/已撤回拒绝、他人附件复制归属。
 */
@ExtendWith(MockitoExtension.class)
class ForwardServiceTest {

    @Mock private FriendChatMessageRepository friendChatMessageRepository;
    @Mock private GroupService groupService;
    @Mock private ChatAttachmentService chatAttachmentService;

    private SendMessageService sendMessageService;
    private NotificationQueryService notificationQueryService;
    private ForwardService service;

    @BeforeEach
    void setUp() {
        sendMessageService = mock(SendMessageService.class);
        notificationQueryService = mock(NotificationQueryService.class);
        service = new ForwardService(friendChatMessageRepository, groupService,
                chatAttachmentService, sendMessageService, notificationQueryService);
    }

    @Test
    void targetMustBeFriendOrGroupExactlyOne() {
        assertThrows(IllegalArgumentException.class, () -> service.forward(3, 11, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.forward(3, 11, 8, 9));
        verify(friendChatMessageRepository, never()).findById(any());
    }

    @Test
    void forwardsTextToFriendWithFreshClientMsgId() {
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(textRow()));
        MessageDTO sent = new MessageDTO();
        sent.setId(99);
        when(sendMessageService.send(eq(3), eq(8), eq("hi"), eq("text"), anyString(), isNull(), any()))
                .thenReturn(sent);

        assertEquals(99, service.forward(3, 11, 8, null).getId());
        // 引用字段不随转发携带
        verify(sendMessageService).send(eq(3), eq(8), eq("hi"), eq("text"), anyString(), isNull(), any());
    }

    @Test
    void forwardsGroupMessageRequiresMembership() {
        FriendChatMessage row = textRow();
        row.setGroupId(9);
        row.setReceiverId(0);
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(row));
        MessageDTO sent = new MessageDTO();
        sent.setId(77);
        when(sendMessageService.sendGroupMessage(eq(3), eq(9), eq("hi"), eq("text"), anyString(), isNull(),
                isNull(), eq(false), any())).thenReturn(sent);

        assertEquals(77, service.forward(3, 11, null, 9).getId());
        verify(groupService).assertMember(3, 9);
    }

    @Test
    void rejectsSystemAndRecalledMessages() {
        FriendChatMessage system = textRow();
        system.setMessageType(MessagePolicy.TYPE_SYSTEM);
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(system));
        assertThrows(IllegalArgumentException.class, () -> service.forward(3, 11, 8, null));

        FriendChatMessage recalled = textRow();
        recalled.setIsRecall(true);
        when(friendChatMessageRepository.findById(12)).thenReturn(Optional.of(recalled));
        assertThrows(IllegalArgumentException.class, () -> service.forward(3, 12, 8, null));
    }

    @Test
    void strangerCannotForward() {
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(textRow()));
        assertThrows(IllegalArgumentException.class, () -> service.forward(9, 11, 8, null));
    }

    @Test
    void foreignAttachmentIsCopiedForForwarder() {
        FriendChatMessage row = textRow();
        row.setMessageType(MessagePolicy.TYPE_IMAGE);
        row.setMessageContent("44");
        // 附件由对方上传（sender 5），转发者 3 仅是接收方
        row.setSenderId(5);
        row.setReceiverId(3);
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(row));
        when(chatAttachmentService.copyFor(3, 44, MessagePolicy.TYPE_IMAGE)).thenReturn(77);
        MessageDTO sent = new MessageDTO();
        sent.setId(99);
        when(sendMessageService.send(eq(3), eq(8), eq("77"), eq("image"), anyString(), isNull(), any()))
                .thenReturn(sent);

        service.forward(3, 11, 8, null);
        // 消息内容替换为复制后的新附件ID
        verify(sendMessageService).send(eq(3), eq(8), eq("77"), eq("image"), anyString(), isNull(), any());
    }

    @Test
    void ownAttachmentForwardedAsIs() {
        FriendChatMessage row = textRow();
        row.setMessageType(MessagePolicy.TYPE_IMAGE);
        row.setMessageContent("44");
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(row));
        MessageDTO sent = new MessageDTO();
        sent.setId(99);
        when(sendMessageService.send(eq(3), eq(8), eq("44"), eq("image"), anyString(), isNull(), any()))
                .thenReturn(sent);

        service.forward(3, 11, 8, null);
        verify(chatAttachmentService, never()).copyFor(anyInt(), anyInt(), anyInt());
    }

    /** 默认构造单聊文本消息：发送者 3 → 接收者 5，供转发者 3 自读。 */
    private static FriendChatMessage textRow() {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(11);
        message.setSenderId(3);
        message.setReceiverId(5);
        message.setMessageType(MessagePolicy.TYPE_TEXT);
        message.setMessageContent("hi");
        return message;
    }
}
