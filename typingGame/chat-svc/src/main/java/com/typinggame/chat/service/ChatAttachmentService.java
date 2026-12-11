package com.typinggame.chat.service;

import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.application.GroupService;
import com.typinggame.chat.support.storage.ChatFileStore;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.file.FilePolicy;
import com.typinggame.dto.message.ChatAttachmentDTO;
import com.typinggame.chat.entity.ChatAttachment;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Set;

/**
 * 领域服务接口。
 */
@Service
public class ChatAttachmentService {
    static final long IMAGE_LIMIT = 5L * 1024 * 1024;
    static final long FILE_LIMIT = 10L * 1024 * 1024;
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Set<String> FILE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp", "pdf", "txt", "zip");
    private static final Set<String> VOICE_EXTENSIONS = Set.of("mp3", "wav", "m4a", "aac", "ogg", "webm");
    private static final Set<String> STICKER_EXTENSIONS = Set.of("png", "gif", "webp");

    private final ChatAttachmentRepository repository;
    private final FriendChatMessageRepository messages;
    private final ChatFileStore fileStore;
    private final GroupService groupService;

    public ChatAttachmentService(ChatAttachmentRepository repository,
                                 FriendChatMessageRepository messages,
                                 ChatFileStore fileStore,
                                 GroupService groupService) {
        this.repository = repository;
        this.messages = messages;
        this.fileStore = fileStore;
        this.groupService = groupService;
    }

    public ChatAttachmentDTO store(Integer ownerId, MultipartFile file) {
        return store(ownerId, file, null);
    }

    /**
     * 上传附件：forcedKind 为空按扩展名自动分类（图片/文件）；
     * 7=语音条（时长由前端录制限制，服务端校验扩展名/大小/媒体类型）、8=自定义表情包。
     */
    public ChatAttachmentDTO store(Integer ownerId, MultipartFile file, Integer forcedKind) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择文件");
        }
        String originalName = FilePolicy.sanitizeName(file.getOriginalFilename());
        String extension = FilePolicy.extensionOf(originalName);
        StoredKind kind = forcedKind == null
                ? classify(extension, file.getContentType())
                : classifyForced(forcedKind, extension, file.getContentType());
        FilePolicy.Validated validated = FilePolicy.validate(originalName, file.getSize(), specFor(kind.kind()));
        String storedName = fileStore.save(file, extension);
        ChatAttachment attachment = new ChatAttachment();
        attachment.setOwnerId(ownerId);
        attachment.setOriginalName(validated.originalName());
        attachment.setStoredName(storedName);
        attachment.setMediaType(kind.mediaType());
        attachment.setSizeBytes(validated.sizeBytes());
        attachment.setKind(kind.kind());
        repository.save(attachment);
        return toDto(attachment);
    }

    /** 附件类型对应的统一校验规格（扩展名白名单 + 大小上限 + 提示文案）。 */
    private static FilePolicy.Spec specFor(int kind) {
        return switch (kind) {
            case MessagePolicy.TYPE_IMAGE -> new FilePolicy.Spec(
                    IMAGE_LIMIT, IMAGE_EXTENSIONS, "图片不能超过 5MB", "只支持 jpg、png、gif、webp 图片");
            case MessagePolicy.TYPE_VOICE -> new FilePolicy.Spec(
                    MessagePolicy.VOICE_MAX_BYTES, VOICE_EXTENSIONS, "语音不能超过 2MB",
                    "只支持 mp3、wav、m4a、aac、ogg、webm 语音");
            case MessagePolicy.TYPE_STICKER -> new FilePolicy.Spec(
                    MessagePolicy.STICKER_MAX_BYTES, STICKER_EXTENSIONS, "表情包不能超过 1MB",
                    "表情包只支持 png、gif、webp");
            default -> new FilePolicy.Spec(
                    FILE_LIMIT, FILE_EXTENSIONS, "文件不能超过 10MB", "只支持 jpg、png、gif、webp、pdf、txt、zip");
        };
    }

    private static StoredKind classifyForced(int kind, String extension, String contentType) {
        if (kind == MessagePolicy.TYPE_VOICE) {
            return voice(extension, contentType);
        }
        if (kind == MessagePolicy.TYPE_STICKER) {
            return sticker(extension, contentType);
        }
        throw new IllegalArgumentException("不支持的附件类型");
    }

    private static StoredKind voice(String extension, String contentType) {
        if (!VOICE_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("只支持 mp3、wav、m4a、aac、ogg、webm 语音");
        }
        if (!FilePolicy.matchesFamily(contentType, "audio/")) {
            throw new IllegalArgumentException("语音类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_VOICE, FilePolicy.mediaTypeFor(extension));
    }

    private static StoredKind sticker(String extension, String contentType) {
        if (!STICKER_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("表情包只支持 png、gif、webp");
        }
        if (!FilePolicy.matchesFamily(contentType, "image/")) {
            throw new IllegalArgumentException("表情包类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_STICKER, FilePolicy.mediaTypeFor(extension));
    }

    public ChatAttachment requireForSend(Integer ownerId, String content, int kind) {
        int id = parseId(content);
        ChatAttachment attachment = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("附件不存在"));
        if (!ownerId.equals(attachment.getOwnerId())) {
            throw new IllegalArgumentException("不能发送别人的附件");
        }
        if (!Integer.valueOf(kind).equals(attachment.getKind())) {
            throw new IllegalArgumentException("附件类型不匹配");
        }
        return attachment;
    }

    public Download loadFor(Integer userId, Integer attachmentId) {
        ChatAttachment attachment = repository.findById(attachmentId)
                .orElseThrow(() -> BusinessException.notFound("附件不存在"));
        if (!canRead(userId, attachment)) {
            throw BusinessException.forbidden("无权下载该附件");
        }
        Path path = fileStore.resolveExisting(attachment.getStoredName());
        if (path == null) {
            throw BusinessException.notFound("附件文件不存在");
        }
        return new Download(toDto(attachment), path);
    }

    /**
     * 转发他人附件：复制一条元数据行指向同一物理文件（新 ownerId 归属），
     * 返回新附件ID；原附件元数据与磁盘文件均不改动。
     */
    public Integer copyFor(Integer ownerId, Integer attachmentId, Integer expectedKind) {
        ChatAttachment source = repository.findById(attachmentId)
                .orElseThrow(() -> new IllegalArgumentException("附件不存在"));
        if (expectedKind != null && !expectedKind.equals(source.getKind())) {
            throw new IllegalArgumentException("附件类型不匹配");
        }
        if (fileStore.resolveExisting(source.getStoredName()) == null) {
            throw new IllegalArgumentException("附件文件不存在");
        }
        ChatAttachment copy = new ChatAttachment();
        copy.setOwnerId(ownerId);
        copy.setOriginalName(source.getOriginalName());
        copy.setStoredName(source.getStoredName());
        copy.setMediaType(source.getMediaType());
        copy.setSizeBytes(source.getSizeBytes());
        copy.setKind(source.getKind());
        repository.save(copy);
        return copy.getId();
    }

    private boolean canRead(Integer userId, ChatAttachment attachment) {
        if (userId.equals(attachment.getOwnerId())) {
            return true;
        }
        String content = String.valueOf(attachment.getId());
        if (messages.existsByMessageContentAndMessageTypeAndSenderId(content, attachment.getKind(), userId)
                || messages.existsByMessageContentAndMessageTypeAndReceiverId(content, attachment.getKind(), userId)) {
            return true;
        }
        // 群消息行 receiver_id=0 哨兵，无法按 receiver 命中；定位任一群消息行后按群成员关系判定
        return messages.findFirstByMessageContentAndMessageTypeAndGroupIdIsNotNull(content, attachment.getKind())
                .map(row -> groupService.memberIds(row.getGroupId()).contains(userId))
                .orElse(false);
    }

    private static int parseId(String content) {
        try {
            return Integer.parseInt(content.trim());
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("附件无效");
        }
    }

    private static ChatAttachmentDTO toDto(ChatAttachment attachment) {
        ChatAttachmentDTO dto = new ChatAttachmentDTO();
        dto.setId(attachment.getId());
        dto.setOriginalName(attachment.getOriginalName());
        dto.setMediaType(attachment.getMediaType());
        dto.setSizeBytes(attachment.getSizeBytes());
        dto.setKind(attachment.getKind());
        return dto;
    }

    private static StoredKind classify(String extension, String contentType) {
        if (IMAGE_EXTENSIONS.contains(extension)) {
            if (!FilePolicy.matchesFamily(contentType, "image/")) {
                throw new IllegalArgumentException("图片类型不匹配");
            }
            return new StoredKind(MessagePolicy.TYPE_IMAGE, FilePolicy.mediaTypeFor(extension));
        }
        if (FILE_EXTENSIONS.contains(extension)) {
            String mediaType = FilePolicy.mediaTypeFor(extension);
            if (!FilePolicy.isCompatible(contentType, mediaType)) {
                throw new IllegalArgumentException("文件类型不匹配");
            }
            return new StoredKind(MessagePolicy.TYPE_FILE, mediaType);
        }
        throw new IllegalArgumentException("只支持 jpg、png、gif、webp、pdf、txt、zip");
    }

    private record StoredKind(int kind, String mediaType) {
    }

    /** 下载载荷：元数据用 DTO，避免 Controller 触碰 entity。 */
    public record Download(ChatAttachmentDTO meta, Path path) {
    }
}
