package com.typinggame.chat.service.im;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 消息类型映射、内容/表情校验、类型展示名与附件归类规则。
 */
class MessagePolicyTest {

    @Test
    void resolveTypeMapsAliasesAndDefaults() {
        assertEquals(MessagePolicy.TYPE_TEXT, MessagePolicy.resolveType(null));
        assertEquals(MessagePolicy.TYPE_TEXT, MessagePolicy.resolveType("  "));
        assertEquals(MessagePolicy.TYPE_TEXT, MessagePolicy.resolveType("friend"));
        assertEquals(MessagePolicy.TYPE_EMOJI, MessagePolicy.resolveType("2"));
        assertEquals(MessagePolicy.TYPE_IMAGE, MessagePolicy.resolveType(" IMAGE "));
        assertEquals(MessagePolicy.TYPE_FILE, MessagePolicy.resolveType("6"));
        assertEquals(MessagePolicy.TYPE_VOICE, MessagePolicy.resolveType("voice"));
        assertEquals(MessagePolicy.TYPE_STICKER, MessagePolicy.resolveType("8"));
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.resolveType("system"));
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.resolveType("gif"));
    }

    @Test
    void requireContentEnforcesPresenceAndLength() {
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.requireContent(null));
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.requireContent("   "));
        assertThrows(IllegalArgumentException.class,
                () -> MessagePolicy.requireContent("x".repeat(MessagePolicy.MAX_LENGTH + 1)));
        MessagePolicy.requireContent("x".repeat(MessagePolicy.MAX_LENGTH));
    }

    @Test
    void requireEmojiAcceptsOnlyWhitelistedStickers() {
        MessagePolicy.requireEmoji("smile");
        MessagePolicy.requireEmoji(" fire ");
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.requireEmoji(null));
        assertThrows(IllegalArgumentException.class, () -> MessagePolicy.requireEmoji("unknown"));
    }

    @Test
    void typeNameMapsSystemAndAttachmentKinds() {
        assertEquals("system", MessagePolicy.typeName(MessagePolicy.TYPE_SYSTEM, false));
        assertEquals("system", MessagePolicy.typeName(MessagePolicy.TYPE_EMOJI, true));
        assertEquals("emoji", MessagePolicy.typeName(MessagePolicy.TYPE_EMOJI, false));
        assertEquals("image", MessagePolicy.typeName(MessagePolicy.TYPE_IMAGE, false));
        assertEquals("file", MessagePolicy.typeName(MessagePolicy.TYPE_FILE, false));
        assertEquals("voice", MessagePolicy.typeName(MessagePolicy.TYPE_VOICE, false));
        assertEquals("sticker", MessagePolicy.typeName(MessagePolicy.TYPE_STICKER, false));
        assertEquals("text", MessagePolicy.typeName(MessagePolicy.TYPE_TEXT, false));
        assertEquals("text", MessagePolicy.typeName(99, false));
    }

    @Test
    void attachmentKindCoversAttachmentTypesOnly() {
        assertEquals(5, MessagePolicy.attachmentKind(MessagePolicy.TYPE_IMAGE).orElseThrow());
        assertEquals(6, MessagePolicy.attachmentKind(MessagePolicy.TYPE_FILE).orElseThrow());
        assertEquals(7, MessagePolicy.attachmentKind(MessagePolicy.TYPE_VOICE).orElseThrow());
        assertEquals(8, MessagePolicy.attachmentKind(MessagePolicy.TYPE_STICKER).orElseThrow());
        assertTrue(MessagePolicy.attachmentKind(MessagePolicy.TYPE_TEXT).isEmpty());
    }

    @Test
    void userEnabledTreatsNullAsEnabled() {
        assertTrue(MessagePolicy.userEnabled(null));
        assertTrue(MessagePolicy.userEnabled(true));
        assertFalse(MessagePolicy.userEnabled(false));
    }
}
