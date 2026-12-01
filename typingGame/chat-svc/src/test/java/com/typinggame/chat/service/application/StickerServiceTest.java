package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.UserStickerRepository;
import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.UserSticker;
import com.typinggame.chat.support.im.MessagePolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 自定义表情包单测：归属与 kind 校验、幂等收藏、上限、排序重写。 */
@ExtendWith(MockitoExtension.class)
class StickerServiceTest {

    @Mock private UserStickerRepository userStickerRepository;
    @Mock private ChatAttachmentRepository chatAttachmentRepository;

    private StickerService service() {
        return new StickerService(userStickerRepository, chatAttachmentRepository);
    }

    @Test
    void addRequiresOwnAttachment() {
        when(chatAttachmentRepository.findById(5)).thenReturn(Optional.of(attachment(8, MessagePolicy.TYPE_STICKER)));
        assertThrows(IllegalArgumentException.class, () -> service().add(7, 5));
    }

    @Test
    void addRequiresStickerKind() {
        when(chatAttachmentRepository.findById(5)).thenReturn(Optional.of(attachment(7, MessagePolicy.TYPE_IMAGE)));
        assertThrows(IllegalArgumentException.class, () -> service().add(7, 5));
    }

    @Test
    void addStoresAndDuplicateIsIdempotent() {
        when(chatAttachmentRepository.findById(5)).thenReturn(Optional.of(attachment(7, MessagePolicy.TYPE_STICKER)));
        when(userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(7)).thenReturn(List.of());
        UserSticker saved = new UserSticker();
        saved.setId(1);
        saved.setUserId(7);
        saved.setAttachmentId(5);
        saved.setSortOrder(0);
        when(userStickerRepository.save(any())).thenReturn(saved);

        assertEquals(1, service().add(7, 5).getId());

        // 重复收藏返回既有行，不再落库
        when(userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(7)).thenReturn(List.of(saved));
        assertEquals(1, service().add(7, 5).getId());
        verify(userStickerRepository, times(1)).save(any());
    }

    @Test
    void addRejectsBeyondLimit() {
        when(chatAttachmentRepository.findById(5)).thenReturn(Optional.of(attachment(7, MessagePolicy.TYPE_STICKER)));
        java.util.List<UserSticker> full = new java.util.ArrayList<>();
        for (int i = 0; i < StickerService.MAX_STICKERS; i++) {
            UserSticker sticker = new UserSticker();
            sticker.setAttachmentId(1000 + i);
            sticker.setSortOrder(i);
            full.add(sticker);
        }
        when(userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(7)).thenReturn(full);
        assertThrows(IllegalArgumentException.class, () -> service().add(7, 5));
    }

    @Test
    void removeRejectsForeignSticker() {
        when(userStickerRepository.findByIdAndUserId(3, 9)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service().remove(9, 3));
    }

    @Test
    void reorderRewritesSortOrderAndIgnoresForeignIds() {
        UserSticker a = sticker(1, 11, 0);
        UserSticker b = sticker(2, 12, 1);
        when(userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(7)).thenReturn(new java.util.ArrayList<>(List.of(a, b)));

        assertTrue(service().reorder(7, List.of(12, 11, 999)));

        // 列表顺序按传入数组重写：12→0、11→1，未收藏的 999 忽略
        assertEquals(1, a.getSortOrder());
        assertEquals(0, b.getSortOrder());
        verify(userStickerRepository, times(2)).save(any());
    }

    private static ChatAttachment attachment(int ownerId, int kind) {
        ChatAttachment attachment = new ChatAttachment();
        attachment.setId(5);
        attachment.setOwnerId(ownerId);
        attachment.setKind(kind);
        return attachment;
    }

    private static UserSticker sticker(int id, int attachmentId, int sortOrder) {
        UserSticker sticker = new UserSticker();
        sticker.setId(id);
        sticker.setUserId(7);
        sticker.setAttachmentId(attachmentId);
        sticker.setSortOrder(sortOrder);
        return sticker;
    }
}
