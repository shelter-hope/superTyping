package com.typinggame.ai.support.safety;

import com.typinggame.ai.config.AiLlmConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AI 内容安全：输入拒绝、输出脱敏、关闭开关后全部放行、空配置不误判、外部审核叠加顺序。 */
class AiContentSafetyGuardTest {

    private AiContentSafetyGuard guard(boolean enabled, int maxChars, List<String> words) {
        AiLlmConfig.AiLlmProperties properties = new AiLlmConfig.AiLlmProperties();
        properties.getSafety().setEnabled(enabled);
        properties.getSafety().setMaxInputChars(maxChars);
        properties.getSafety().setBlockedWords(words);
        properties.getSafety().setMask("***");
        return new AiContentSafetyGuard(properties);
    }

    private AiLlmConfig.AiLlmProperties properties(boolean enabled, int maxChars, List<String> words) {
        AiLlmConfig.AiLlmProperties properties = new AiLlmConfig.AiLlmProperties();
        properties.getSafety().setEnabled(enabled);
        properties.getSafety().setMaxInputChars(maxChars);
        properties.getSafety().setBlockedWords(words);
        properties.getSafety().setMask("***");
        return properties;
    }

    @Test
    void rejectsOverlongInput() {
        AiContentSafetyGuard guard = guard(true, 5, List.of());

        assertEquals("输入内容不能超过5个字符。", guard.rejectReason("123456"));
        assertNull(guard.rejectReason("12345"));
    }

    @Test
    void rejectsBlockedWordCaseInsensitively() {
        AiContentSafetyGuard guard = guard(true, 4000, List.of("Spam"));

        assertEquals("输入包含不当内容，请调整后再试。", guard.rejectReason("this is SPAM"));
        assertNull(guard.rejectReason("this is fine"));
    }

    @Test
    void masksBlockedWordInOutputAndReportsMasked() {
        AiContentSafetyGuard guard = guard(true, 4000, List.of("bad", "spam"));

        AiContentSafetyGuard.SanitizedOutput output = guard.sanitize("BAD answer and Spam here");

        assertEquals("*** answer and *** here", output.content());
        assertTrue(output.masked());
    }

    @Test
    void cleanOutputIsUnchanged() {
        AiContentSafetyGuard guard = guard(true, 4000, List.of("spam"));

        AiContentSafetyGuard.SanitizedOutput output = guard.sanitize("正常训练建议");

        assertEquals("正常训练建议", output.content());
        assertFalse(output.masked());
    }

    @Test
    void disabledGuardAllowsEverything() {
        AiContentSafetyGuard guard = guard(false, 1, List.of("spam"));

        assertNull(guard.rejectReason("spam spam"));
        assertEquals("spam", guard.sanitize("spam").content());
        assertFalse(guard.sanitize("spam").masked());
    }

    @Test
    void blankWordsAreIgnored() {
        AiContentSafetyGuard guard = guard(true, 4000, List.of("", "  "));

        assertNull(guard.rejectReason("任何内容"));
        assertFalse(guard.sanitize("任何内容").masked());
    }

    @Test
    void delegatesToExternalModerationAfterLocalRulesPass() {
        AiContentSafetyGuard guard = new AiContentSafetyGuard(properties(true, 4000, List.of()),
                text -> "涉及违规内容");

        assertEquals("涉及违规内容", guard.rejectReason("正常内容"));
    }

    @Test
    void localBlockedWordSkipsExternalModeration() {
        AtomicBoolean called = new AtomicBoolean(false);
        AiContentSafetyGuard guard = new AiContentSafetyGuard(properties(true, 4000, List.of("spam")),
                text -> {
                    called.set(true);
                    return "外部审核拒绝";
                });

        assertEquals("输入包含不当内容，请调整后再试。", guard.rejectReason("SPAM"));
        assertFalse(called.get());
    }

    @Test
    void disabledSafetySkipsExternalModeration() {
        AtomicBoolean called = new AtomicBoolean(false);
        AiContentSafetyGuard guard = new AiContentSafetyGuard(properties(false, 1, List.of()),
                text -> {
                    called.set(true);
                    return "外部审核拒绝";
                });

        assertNull(guard.rejectReason("任意内容"));
        assertFalse(called.get());
    }
}
