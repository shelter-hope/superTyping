package com.typinggame.ai.support.safety;

/**
 * 外部内容审核适配：本地关键词过滤通过后调用，返回拒绝原因；null 表示放行。
 * 实现类由 `ai.moderation.enabled` 条件装配，业务层无需感知是否启用。
 */
@FunctionalInterface
public interface ContentModerationService {

    /** 审核输入文本；返回可直接展示的拒绝原因，null 表示通过。 */
    String rejectionReason(String text);
}
