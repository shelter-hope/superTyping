package com.typinggame.chat.service.application;

import com.typinggame.chat.dto.StickerDTO;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.UserStickerRepository;
import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.UserSticker;
import com.typinggame.chat.service.im.MessagePolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户自定义表情包领域服务：列表 / 收藏 / 移除 / 排序。
 * 收藏对象必须是本人上传的 chat_attachment kind=8（表情包）附件；
 * 重复收藏幂等返回既有行；排序按传入 attachmentId 顺序重写 sort_order。
 */
@Service
public class StickerService {
    /** 表情包收藏上限：防止无界增长。 */
    public static final int MAX_STICKERS = 100;

    private final UserStickerRepository userStickerRepository;
    private final ChatAttachmentRepository chatAttachmentRepository;

    public StickerService(UserStickerRepository userStickerRepository,
                          ChatAttachmentRepository chatAttachmentRepository) {
        this.userStickerRepository = userStickerRepository;
        this.chatAttachmentRepository = chatAttachmentRepository;
    }

    /** 我的表情包列表（按 sort_order 稳定排序）。 */
    public List<StickerDTO> listMy(Integer userId) {
        return userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    /** 收藏表情包：校验附件归属与 kind；重复收藏幂等返回既有行。 */
    @Transactional
    public StickerDTO add(Integer userId, Integer attachmentId) {
        ChatAttachment attachment = chatAttachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new IllegalArgumentException("表情包不存在"));
        if (!userId.equals(attachment.getOwnerId())) {
            throw new IllegalArgumentException("只能收藏自己上传的表情包");
        }
        if (!Integer.valueOf(MessagePolicy.TYPE_STICKER).equals(attachment.getKind())) {
            throw new IllegalArgumentException("只能收藏表情包图片（png/gif/webp）");
        }
        List<UserSticker> existing = userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(userId);
        for (UserSticker sticker : existing) {
            if (sticker.getAttachmentId().equals(attachmentId)) {
                return toDto(sticker);
            }
        }
        if (existing.size() >= MAX_STICKERS) {
            throw new IllegalArgumentException("表情包收藏已达上限 " + MAX_STICKERS + " 个");
        }
        UserSticker sticker = new UserSticker();
        sticker.setUserId(userId);
        sticker.setAttachmentId(attachmentId);
        sticker.setSortOrder(existing.size());
        return toDto(userStickerRepository.save(sticker));
    }

    /** 移除收藏：归属校验在 findByIdAndUserId。 */
    @Transactional
    public boolean remove(Integer userId, Integer stickerId) {
        UserSticker sticker = userStickerRepository.findByIdAndUserId(stickerId, userId)
                .orElseThrow(() -> new IllegalArgumentException("表情包不存在"));
        userStickerRepository.delete(sticker);
        return true;
    }

    /** 重排序：按传入 attachmentId 顺序重写 sort_order；未列出的保持原序（追加在后）。 */
    @Transactional
    public boolean reorder(Integer userId, List<Integer> attachmentIds) {
        List<UserSticker> stickers = userStickerRepository.findByUserIdOrderBySortOrderAscIdAsc(userId);
        Set<Integer> known = new HashSet<>();
        stickers.forEach(sticker -> known.add(sticker.getAttachmentId()));
        // 只接受本人收藏内的 attachmentId，去重防脏数据
        List<Integer> ordered = new ArrayList<>();
        if (attachmentIds != null) {
            attachmentIds.stream().filter(known::contains).distinct().forEach(ordered::add);
        }
        for (int index = 0; index < ordered.size(); index++) {
            for (UserSticker sticker : stickers) {
                if (sticker.getAttachmentId().equals(ordered.get(index))) {
                    sticker.setSortOrder(index);
                    userStickerRepository.save(sticker);
                }
            }
        }
        return true;
    }

    private StickerDTO toDto(UserSticker sticker) {
        StickerDTO dto = new StickerDTO();
        dto.setId(sticker.getId());
        dto.setAttachmentId(sticker.getAttachmentId());
        dto.setSortOrder(sticker.getSortOrder());
        return dto;
    }
}
