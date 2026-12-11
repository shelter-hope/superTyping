package com.typinggame.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 对话配额快照：按自然日（Asia/Shanghai）统计，供前端提示剩余额度。
 * limit <= 0 表示不限制；Redis 不可用时返回 limit 与已用 0，不阻断对话。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiQuotaDTO {
    private Integer dailyMessageLimit;
    private Integer messagesUsed;
    private Integer remainingMessages;
    private Integer dailyCharLimit;
    private Integer charsUsed;
    private Integer remainingChars;
}
