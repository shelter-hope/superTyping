package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.ChatGroup;
import com.typinggame.chat.entity.ChatGroupMember;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.ChatGroupMemberRepository;
import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.repository.UserStickerRepository;
import com.typinggame.chat.support.storage.ChatFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountDataDeletionServiceTest {

    private UserConversationRepository conversationRepository;
    private FriendChatMessageRepository messageRepository;
    private SystemNotificationRepository notificationRepository;
    private UserStickerRepository stickerRepository;
    private ChatAttachmentRepository attachmentRepository;
    private ChatGroupRepository groupRepository;
    private ChatGroupMemberRepository groupMemberRepository;
    private ChatFileStore fileStore;
    private AccountDataDeletionService service;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(UserConversationRepository.class);
        messageRepository = mock(FriendChatMessageRepository.class);
        notificationRepository = mock(SystemNotificationRepository.class);
        stickerRepository = mock(UserStickerRepository.class);
        attachmentRepository = mock(ChatAttachmentRepository.class);
        groupRepository = mock(ChatGroupRepository.class);
        groupMemberRepository = mock(ChatGroupMemberRepository.class);
        fileStore = mock(ChatFileStore.class);
        service = new AccountDataDeletionService(conversationRepository, messageRepository, notificationRepository,
                stickerRepository, attachmentRepository, groupRepository, groupMemberRepository, fileStore);
    }

    @Test
    void deletesOwnConversationsAndAnonymizesMessagesLeftToOthers() {
        when(attachmentRepository.findByOwnerId(3)).thenReturn(List.of(attachment("stored-1.png")));
        UserConversation conversation = new UserConversation();
        conversation.setId(11);
        when(conversationRepository.findByUserId(3)).thenReturn(List.of(conversation));

        assertThat(service.deleteUserData(3)).isTrue();

        verify(notificationRepository).deleteByUserId(3);
        verify(stickerRepository).deleteByUserId(3);
        verify(fileStore).deleteQuietly("stored-1.png");
        verify(attachmentRepository).deleteByOwnerId(3);
        verify(messageRepository).deleteByConversationIds(List.of(11));
        verify(conversationRepository).deleteByUserId(3);
        verify(messageRepository).anonymizeBySenderId(3, AccountDataDeletionService.DELETED_USER_PLACEHOLDER);
        verify(groupMemberRepository).deleteByUserId(3);
    }

    @Test
    void transfersOwnedGroupToRemainingMember() {
        ChatGroup group = group(8, 3);
        when(groupRepository.findByOwnerId(3)).thenReturn(List.of(group));
        when(groupMemberRepository.findByGroupIdOrderByRoleAscJoinTimeAsc(8))
                .thenReturn(List.of(member(8, 3), member(8, 5)));

        service.deleteUserData(3);

        assertThat(group.getOwnerId()).isEqualTo(5);
        verify(groupRepository).save(group);
        verify(groupRepository, never()).delete(group);
        verify(conversationRepository, never()).deleteByGroupId(8);
    }

    @Test
    void dissolvesOwnedGroupWithoutSuccessor() {
        ChatGroup group = group(9, 3);
        when(groupRepository.findByOwnerId(3)).thenReturn(List.of(group));
        when(groupMemberRepository.findByGroupIdOrderByRoleAscJoinTimeAsc(9)).thenReturn(List.of(member(9, 3)));

        service.deleteUserData(3);

        verify(conversationRepository).deleteByGroupId(9);
        verify(messageRepository).deleteByGroupId(9);
        verify(groupMemberRepository).deleteByGroupId(9);
        verify(groupRepository).delete(group);
    }

    private static ChatAttachment attachment(String storedName) {
        ChatAttachment attachment = new ChatAttachment();
        attachment.setOwnerId(3);
        attachment.setStoredName(storedName);
        return attachment;
    }

    private static ChatGroup group(int id, int ownerId) {
        ChatGroup group = new ChatGroup();
        group.setId(id);
        group.setOwnerId(ownerId);
        return group;
    }

    private static ChatGroupMember member(int groupId, int userId) {
        ChatGroupMember member = new ChatGroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        return member;
    }
}
