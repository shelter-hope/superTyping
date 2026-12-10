package com.typinggame.chat.service.im;

import java.util.Set;

/**
 * 消息业务策略：类型映射、内容/表情校验、附件归类与上限。
 * 属于业务规则（易变）而非传输实现，故放在 service 层；WebSocket/Redis 等传输适配只允许依赖本类。
 */
public final class MessagePolicy {
    public static final int MAX_LENGTH = 500;
    public static final int TYPE_TEXT = 1;
    public static final int TYPE_EMOJI = 2;
    public static final int TYPE_IMAGE = 5;
    public static final int TYPE_FILE = 6;
    /** 语音条，附件 kind 同为 7，上限 2MB / 60 秒。 */
    public static final int TYPE_VOICE = 7;
    /** 自定义表情包（chat_attachment kind=8，单张上限 1MB）。内置表情仍走 TYPE_EMOJI。 */
    public static final int TYPE_STICKER = 8;
    /** 系统私信。2 按表注释留给表情，旧数据里发给自己的 2 仍按系统消息读。 */
    public static final int TYPE_SYSTEM = 9;
    public static final int VOICE_MAX_BYTES = 2 * 1024 * 1024;
    public static final int VOICE_MAX_SECONDS = 60;
    public static final int STICKER_MAX_BYTES = 1024 * 1024;
    /** 与 {@link com.typinggame.common.im.ImContracts#RECALL_MINUTES} 保持一致。 */
    public static final int RECALL_MINUTES = com.typinggame.common.im.ImContracts.RECALL_MINUTES;
    public static final Set<String> STICKERS = Set.of("smile", "wave", "gg", "fire", "think");

    private MessagePolicy() {
    }

    public static int resolveType(String type) {
        String value = type == null ? "text" : type.trim().toLowerCase();
        return switch (value) {
            case "", "text", "friend", "1" -> TYPE_TEXT;
            case "emoji", "2" -> TYPE_EMOJI;
            case "image", "5" -> TYPE_IMAGE;
            case "file", "6" -> TYPE_FILE;
            case "voice", "7" -> TYPE_VOICE;
            case "sticker", "8" -> TYPE_STICKER;
            case "system" -> throw new IllegalArgumentException("不能发送系统消息");
            default -> throw new IllegalArgumentException("不支持的消息类型");
        };
    }

    public static void requireChatType(String type) {
        resolveType(type);
    }

    public static void requireContent(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("消息不能为空");
        }
        if (content.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("消息不能超过 " + MAX_LENGTH + " 字");
        }
    }

    public static void requireEmoji(String stickerId) {
        if (stickerId == null || !STICKERS.contains(stickerId.trim())) {
            throw new IllegalArgumentException("未知表情");
        }
    }

    public static String typeName(int messageType, boolean selfAddressed) {
        if (messageType == TYPE_SYSTEM || (messageType == TYPE_EMOJI && selfAddressed)) {
            return "system";
        }
        return switch (messageType) {
            case TYPE_EMOJI -> "emoji";
            case TYPE_IMAGE -> "image";
            case TYPE_FILE -> "file";
            case TYPE_VOICE -> "voice";
            case TYPE_STICKER -> "sticker";
            default -> "text";
        };
    }

    /** 消息类型 → 附件 kind（上传分类），非附件类消息返回空。 */
    public static java.util.Optional<Integer> attachmentKind(int messageType) {
        return switch (messageType) {
            case TYPE_IMAGE -> java.util.Optional.of(5);
            case TYPE_FILE -> java.util.Optional.of(6);
            case TYPE_VOICE -> java.util.Optional.of(7);
            case TYPE_STICKER -> java.util.Optional.of(8);
            default -> java.util.Optional.empty();
        };
    }

    public static boolean userEnabled(Boolean enabled) {
        return enabled == null || enabled;
    }
}
