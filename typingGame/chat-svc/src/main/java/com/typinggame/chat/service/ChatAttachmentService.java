package com.typinggame.chat.service;

import com.typinggame.chat.support.im.MessagePolicy;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.application.GroupService;
import com.typinggame.chat.support.storage.ChatFileStore;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.message.ChatAttachmentDTO;
import com.typinggame.chat.entity.ChatAttachment;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Locale;

/**
 * 领域服务接口。
 */
@Service
public class ChatAttachmentService {
    static final long IMAGE_LIMIT = 5L * 1024 * 1024;
    static final long FILE_LIMIT = 10L * 1024 * 1024;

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
        String originalName = safeName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        StoredKind kind = forcedKind == null
                ? classify(extension, file.getContentType())
                : classifyForced(forcedKind, extension, file.getContentType());
        long size = file.getSize();
        long limit = limitFor(kind.kind());
        if (size <= 0 || size > limit) {
            throw new IllegalArgumentException(sizeHint(kind.kind()));
        }
        String storedName = fileStore.save(file, extension);
        ChatAttachment attachment = new ChatAttachment();
        attachment.setOwnerId(ownerId);
        attachment.setOriginalName(originalName);
        attachment.setStoredName(storedName);
        attachment.setMediaType(kind.mediaType());
        attachment.setSizeBytes(size);
        attachment.setKind(kind.kind());
        repository.save(attachment);
        return toDto(attachment);
    }

    /** 按消息类型限定大小上限（图片 5MB / 语音 2MB / 表情包 1MB / 文件 10MB）。 */
    private static long limitFor(int kind) {
        return switch (kind) {
            case MessagePolicy.TYPE_IMAGE -> IMAGE_LIMIT;
            case MessagePolicy.TYPE_VOICE -> MessagePolicy.VOICE_MAX_BYTES;
            case MessagePolicy.TYPE_STICKER -> MessagePolicy.STICKER_MAX_BYTES;
            default -> FILE_LIMIT;
        };
    }

    private static String sizeHint(int kind) {
        return switch (kind) {
            case MessagePolicy.TYPE_IMAGE -> "图片不能超过 5MB";
            case MessagePolicy.TYPE_VOICE -> "语音不能超过 2MB";
            case MessagePolicy.TYPE_STICKER -> "表情包不能超过 1MB";
            default -> "文件不能超过 10MB";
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
        String media = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String defaultMedia = switch (extension) {
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "m4a" -> "audio/mp4";
            case "aac" -> "audio/aac";
            case "ogg" -> "audio/ogg";
            case "webm" -> "audio/webm";
            default -> throw new IllegalArgumentException("只支持 mp3、wav、m4a、aac、ogg、webm 语音");
        };
        if (!media.isBlank() && !media.startsWith("audio/") && !"application/octet-stream".equals(media)) {
            throw new IllegalArgumentException("语音类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_VOICE,
                media.isBlank() || "application/octet-stream".equals(media) ? defaultMedia : media);
    }

    private static StoredKind sticker(String extension, String contentType) {
        String media = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String defaultMedia = switch (extension) {
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> throw new IllegalArgumentException("表情包只支持 png、gif、webp");
        };
        if (!media.isBlank() && !media.startsWith("image/") && !"application/octet-stream".equals(media)) {
            throw new IllegalArgumentException("表情包类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_STICKER,
                media.isBlank() || "application/octet-stream".equals(media) ? defaultMedia : media);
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

    static String safeName(String original) {
        String name = original == null ? "" : Path.of(original).getFileName().toString();
        name = name.replaceAll("[\\r\\n\\\\\"']", "_").trim();
        if (name.length() > 200) {
            name = name.substring(name.length() - 200);
        }
        return name.isBlank() ? "file" : name;
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static StoredKind classify(String extension, String contentType) {
        String media = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "jpg", "jpeg" -> image("image/jpeg", media);
            case "png" -> image("image/png", media);
            case "gif" -> image("image/gif", media);
            case "webp" -> image("image/webp", media);
            case "pdf" -> file("application/pdf", media);
            case "txt" -> file("text/plain", media);
            case "zip" -> file("application/zip", media);
            default -> throw new IllegalArgumentException("只支持 jpg、png、gif、webp、pdf、txt、zip");
        };
    }

    private static StoredKind image(String mediaType, String provided) {
        if (!provided.isBlank() && !provided.startsWith("image/") && !"application/octet-stream".equals(provided)) {
            throw new IllegalArgumentException("图片类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_IMAGE, mediaType);
    }

    private static StoredKind file(String mediaType, String provided) {
        if (!provided.isBlank()
                && !"application/octet-stream".equals(provided)
                && !provided.equals(mediaType)
                && !(mediaType.equals("application/zip") && provided.equals("application/x-zip-compressed"))
                && !(mediaType.equals("text/plain") && provided.startsWith("text/"))) {
            throw new IllegalArgumentException("文件类型不匹配");
        }
        return new StoredKind(MessagePolicy.TYPE_FILE, mediaType);
    }

    private record StoredKind(int kind, String mediaType) {
    }

    /** 下载载荷：元数据用 DTO，避免 Controller 触碰 entity。 */
    public record Download(ChatAttachmentDTO meta, Path path) {
    }
}
