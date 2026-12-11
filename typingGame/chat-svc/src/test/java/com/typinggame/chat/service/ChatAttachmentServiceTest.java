package com.typinggame.chat.service;

import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.application.GroupService;
import com.typinggame.chat.support.storage.ChatFileStore;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.dto.message.ChatAttachmentDTO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatAttachmentServiceTest {

    private final ChatAttachmentRepository repository = mock(ChatAttachmentRepository.class);
    private final FriendChatMessageRepository messages = mock(FriendChatMessageRepository.class);
    private final ChatFileStore fileStore = new ChatFileStore("target/chat-files-test");
    private final GroupService groupService = mock(GroupService.class);
    private final ChatAttachmentService service = new ChatAttachmentService(repository, messages, fileStore, groupService);

    @Test
    void strangerCannotDownload() {
        ChatAttachment attachment = imageOwnedBy(1);
        when(repository.findById(3)).thenReturn(Optional.of(attachment));
        when(messages.existsByMessageContentAndMessageTypeAndSenderId("3", MessagePolicy.TYPE_IMAGE, 9)).thenReturn(false);
        when(messages.existsByMessageContentAndMessageTypeAndReceiverId("3", MessagePolicy.TYPE_IMAGE, 9)).thenReturn(false);
        when(messages.findFirstByMessageContentAndMessageTypeAndGroupIdIsNotNull("3", MessagePolicy.TYPE_IMAGE))
                .thenReturn(Optional.empty());

        BusinessException error = assertThrows(BusinessException.class, () -> service.loadFor(9, 3));
        assertEquals(403, error.getCode());
    }

    @Test
    void participantPassesTheAcl() {
        ChatAttachment attachment = imageOwnedBy(1);
        when(repository.findById(3)).thenReturn(Optional.of(attachment));
        when(messages.existsByMessageContentAndMessageTypeAndReceiverId("3", MessagePolicy.TYPE_IMAGE, 5)).thenReturn(true);

        BusinessException missingFile = assertThrows(BusinessException.class, () -> service.loadFor(5, 3));
        assertEquals(404, missingFile.getCode());
    }

    @Test
    void sendRequiresOwnerAndMatchingKind() {
        ChatAttachment attachment = imageOwnedBy(1);
        when(repository.findById(3)).thenReturn(Optional.of(attachment));

        assertEquals(3, service.requireForSend(1, "3", MessagePolicy.TYPE_IMAGE).getId());
        assertThrows(IllegalArgumentException.class, () -> service.requireForSend(5, "3", MessagePolicy.TYPE_IMAGE));
        assertThrows(IllegalArgumentException.class, () -> service.requireForSend(1, "3", MessagePolicy.TYPE_FILE));
    }

    @Test
    void storeUsesUnifiedPolicyForKindAndMediaType() {
        MockMultipartFile file = new MockMultipartFile("file", "photo.PNG", "image/png", new byte[]{1, 2, 3});

        ChatAttachmentDTO dto = service.store(1, file, null);

        assertEquals("photo.PNG", dto.getOriginalName());
        assertEquals("image/png", dto.getMediaType());
        assertEquals(MessagePolicy.TYPE_IMAGE, dto.getKind());
        assertEquals(3L, dto.getSizeBytes());
    }

    @Test
    void storeRejectsOversizeImageByUnifiedSizeHint() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "big.png", "image/png", new byte[(int) ChatAttachmentService.IMAGE_LIMIT + 1]);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.store(1, file, null));
        assertEquals("图片不能超过 5MB", error.getMessage());
    }

    private static ChatAttachment imageOwnedBy(int ownerId) {
        ChatAttachment attachment = new ChatAttachment();
        attachment.setId(3);
        attachment.setOwnerId(ownerId);
        attachment.setKind(MessagePolicy.TYPE_IMAGE);
        attachment.setStoredName("missing.png");
        attachment.setOriginalName("a.png");
        attachment.setMediaType("image/png");
        attachment.setSizeBytes(10L);
        return attachment;
    }
}
