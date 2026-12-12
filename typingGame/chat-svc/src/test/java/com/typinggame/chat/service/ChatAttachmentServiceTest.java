package com.typinggame.chat.service;

import com.typinggame.chat.entity.FriendChatMessage;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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

    @Test
    void storeRejectsEmptyFile() {
        assertThrows(IllegalArgumentException.class, () -> service.store(1, null, null));
        MockMultipartFile empty = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> service.store(1, empty, null));
    }

    @Test
    void storeClassifiesDocumentAndRejectsUnknownOrMismatchedTypes() {
        ChatAttachmentDTO pdf = service.store(1, new MockMultipartFile(
                "file", "doc.pdf", "application/pdf", new byte[]{1}), null);
        assertEquals(MessagePolicy.TYPE_FILE, pdf.getKind());
        assertEquals("application/pdf", pdf.getMediaType());

        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "evil.exe", "application/octet-stream", new byte[]{1}), null));
        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "a.png", "text/plain", new byte[]{1}), null));
        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "a.pdf", "text/plain", new byte[]{1}), null));
    }

    @Test
    void storeForcedVoiceValidatesExtensionAndMediaFamily() {
        ChatAttachmentDTO voice = service.store(1, new MockMultipartFile(
                "file", "v.mp3", "audio/mpeg", new byte[]{1}), MessagePolicy.TYPE_VOICE);
        assertEquals(MessagePolicy.TYPE_VOICE, voice.getKind());
        assertEquals("audio/mpeg", voice.getMediaType());

        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "v.txt", "audio/mpeg", new byte[]{1}), MessagePolicy.TYPE_VOICE));
        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "v.mp3", "text/plain", new byte[]{1}), MessagePolicy.TYPE_VOICE));
    }

    @Test
    void storeForcedStickerValidatesExtensionAndMediaFamily() {
        ChatAttachmentDTO sticker = service.store(1, new MockMultipartFile(
                "file", "s.webp", "image/webp", new byte[]{1}), MessagePolicy.TYPE_STICKER);
        assertEquals(MessagePolicy.TYPE_STICKER, sticker.getKind());

        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "s.txt", "image/webp", new byte[]{1}), MessagePolicy.TYPE_STICKER));
        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "s.webp", "text/plain", new byte[]{1}), MessagePolicy.TYPE_STICKER));
        assertThrows(IllegalArgumentException.class, () -> service.store(1,
                new MockMultipartFile("file", "s.png", "image/png", new byte[]{1}), MessagePolicy.TYPE_IMAGE));
    }

    @Test
    void requireForSendRejectsInvalidIdAndMissingAttachment() {
        assertThrows(IllegalArgumentException.class, () -> service.requireForSend(1, "abc", MessagePolicy.TYPE_IMAGE));
        when(repository.findById(3)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.requireForSend(1, "3", MessagePolicy.TYPE_IMAGE));
    }

    @Test
    void loadForMissingAttachmentOrFileReturnsNotFound() {
        when(repository.findById(3)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class, () -> service.loadFor(1, 3)).getCode());

        when(repository.findById(3)).thenReturn(Optional.of(imageOwnedBy(1)));
        assertEquals(404, assertThrows(BusinessException.class, () -> service.loadFor(1, 3)).getCode());
    }

    @Test
    void groupMemberPassesAclViaAnyGroupMessageRow() {
        ChatAttachment attachment = imageOwnedBy(1);
        when(repository.findById(3)).thenReturn(Optional.of(attachment));
        FriendChatMessage groupRow = new FriendChatMessage();
        groupRow.setGroupId(10);
        when(messages.findFirstByMessageContentAndMessageTypeAndGroupIdIsNotNull("3", MessagePolicy.TYPE_IMAGE))
                .thenReturn(Optional.of(groupRow));
        when(groupService.memberIds(10)).thenReturn(Set.of(9));

        // 群成员可读：通过 ACL 后因物理文件缺失返回 404，而非 403
        assertEquals(404, assertThrows(BusinessException.class, () -> service.loadFor(9, 3)).getCode());
    }

    @Test
    void copyForClonesMetadataAndRejectsMismatchOrMissingFile() {
        ChatAttachment[] stored = new ChatAttachment[1];
        when(repository.save(any(ChatAttachment.class))).thenAnswer(invocation -> {
            ChatAttachment attachment = invocation.getArgument(0);
            if (attachment.getId() == null) {
                attachment.setId(3);
                stored[0] = attachment;
            }
            return attachment;
        });
        MockMultipartFile file = new MockMultipartFile("file", "source.png", "image/png", new byte[]{1, 2});
        service.store(1, file, null);
        ChatAttachment source = stored[0];
        when(repository.findById(3)).thenReturn(Optional.of(source));

        assertEquals(3, service.copyFor(2, 3, MessagePolicy.TYPE_IMAGE));
        org.mockito.ArgumentCaptor<ChatAttachment> saves = org.mockito.ArgumentCaptor.forClass(ChatAttachment.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.times(2)).save(saves.capture());
        ChatAttachment copy = saves.getAllValues().get(1);
        assertEquals(2, copy.getOwnerId());
        assertEquals(source.getStoredName(), copy.getStoredName());
        assertEquals(source.getKind(), copy.getKind());

        when(repository.findById(3)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.copyFor(2, 3, null));
        when(repository.findById(3)).thenReturn(Optional.of(source));
        assertThrows(IllegalArgumentException.class, () -> service.copyFor(2, 3, MessagePolicy.TYPE_VOICE));

        ChatAttachment missingFile = imageOwnedBy(1);
        missingFile.setStoredName("missing-source.png");
        when(repository.findById(3)).thenReturn(Optional.of(missingFile));
        assertThrows(IllegalArgumentException.class, () -> service.copyFor(2, 3, null));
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
