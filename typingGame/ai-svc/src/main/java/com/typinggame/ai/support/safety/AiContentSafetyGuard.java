package com.typinggame.ai.support.safety;

import com.typinggame.ai.config.AiLlmConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 内容安全：输入命中违禁词/超长时拒绝，输出命中违禁词时脱敏。
 *
 * <p>违禁词来自外部配置 `ai.safety.blocked-words`（环境变量 `AI_SAFETY_BLOCKED_WORDS`），
 * 大小写不敏感；本地关键词过滤之后可叠加外部审核 {@link ContentModerationService}
 * （`ai.moderation.enabled=true` 时生效）。日志中**不输出原文**，仅记录命中事实，避免二次泄露。</p>
 *
 * <p>线程安全：构造后只读，可并发调用。</p>
 */
@Component
public class AiContentSafetyGuard {

    private final AiLlmConfig.AiLlmProperties.Safety config;
    private final List<String> blockedWords;
    private final ContentModerationService contentModerationService;

    @Autowired
    public AiContentSafetyGuard(AiLlmConfig.AiLlmProperties properties,
                                ContentModerationService contentModerationService) {
        this.config = properties.getSafety();
        this.blockedWords = config.getBlockedWords().stream()
                .filter(word -> word != null && !word.isBlank())
                .map(String::trim)
                .toList();
        this.contentModerationService = contentModerationService;
    }

    /** 单测入口：不接外部审核，等价于关闭 `ai.moderation.enabled`。 */
    AiContentSafetyGuard(AiLlmConfig.AiLlmProperties properties) {
        this(properties, text -> null);
    }

    /**
     * 输入校验；通过返回 null，拒绝返回可直接展示给用户的原因。
     * 先走本地确定性规则（成本低），通过后再调用外部审核，避免为明显违规内容付出远程调用。
     */
    public String rejectReason(String message) {
        if (!config.isEnabled() || message == null) {
            return null;
        }
        int maxChars = config.getMaxInputChars();
        if (maxChars > 0 && message.length() > maxChars) {
            return "输入内容不能超过" + maxChars + "个字符。";
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        for (String word : blockedWords) {
            if (normalized.contains(word.toLowerCase(Locale.ROOT))) {
                return "输入包含不当内容，请调整后再试。";
            }
        }
        return contentModerationService.rejectionReason(message);
    }

    /** 输出脱敏：命中词替换为配置的掩码，掩码本身不参与再次匹配。 */
    public SanitizedOutput sanitize(String reply) {
        if (!config.isEnabled() || reply == null || blockedWords.isEmpty()) {
            return new SanitizedOutput(reply, false);
        }
        String sanitized = reply;
        for (String word : blockedWords) {
            sanitized = Pattern.compile(Pattern.quote(word), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(sanitized)
                    .replaceAll(Matcher.quoteReplacement(config.getMask()));
        }
        return new SanitizedOutput(sanitized, !sanitized.equals(reply));
    }

    /** 脱敏结果；masked 仅用于审计日志（不记录原始内容）。 */
    public record SanitizedOutput(String content, boolean masked) {
    }
}
