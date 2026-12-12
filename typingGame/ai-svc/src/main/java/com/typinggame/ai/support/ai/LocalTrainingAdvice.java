package com.typinggame.ai.support.ai;

import com.typinggame.dto.ai.AiTrainingSummaryDTO;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 供应商全部不可用时的本地规则型建议：只依据既有训练摘要拼装确定性文案。
 *
 * <p>边界：不调用任何外部服务、不虚构摘要中不存在的训练数据；摘要为空时给出通用起步建议。
 * 该文案用于替换网关的统一降级提示，保证未配置 AI 供应商时对话仍有可用反馈。
 */
public final class LocalTrainingAdvice {

    static final String PREFIX = "AI 服务暂时不可用，以下是根据你最近训练数据的本地建议：";

    static final String GENERIC = "建议先完成几局训练，系统会按准确率与易错字符给出针对性建议。";

    private static final Map<String, String> MODE_LABELS = Map.of(
            "endless", "无尽适应",
            "dictionary", "词源界定",
            "limit", "限时冲刺");

    /** 易错字符最多展示 5 个，避免本地建议本身过长。 */
    private static final int MAX_FOCUS_CHARS = 5;

    private LocalTrainingAdvice() {
    }

    public static String compose(AiTrainingSummaryDTO summary) {
        StringBuilder advice = new StringBuilder(PREFIX);
        if (summary == null) {
            return advice.append(GENERIC).toString();
        }
        appendPerformance(advice, summary.getRecentAccuracy(), summary.getRecentSpeed());
        appendFocusChars(advice, summary.getFocusChars());
        appendText(advice, summary.getErrorComparisonSummary());
        appendMode(advice, summary.getSuggestedMode());
        if (advice.length() == PREFIX.length()) {
            advice.append(GENERIC);
        }
        return advice.toString();
    }

    private static void appendPerformance(StringBuilder advice, Double accuracy, Double speed) {
        if (accuracy == null && speed == null) {
            return;
        }
        advice.append("近期");
        if (accuracy != null) {
            advice.append("平均准确率 ").append(format(accuracy)).append("%");
        }
        if (accuracy != null && speed != null) {
            advice.append("，");
        }
        if (speed != null) {
            advice.append("平均速度 ").append(format(speed)).append(" 字符/分钟");
        }
        advice.append("。");
    }

    private static void appendFocusChars(StringBuilder advice, List<String> focusChars) {
        if (focusChars == null || focusChars.isEmpty()) {
            return;
        }
        List<String> limited = focusChars.stream()
                .filter(chars -> chars != null && !chars.isBlank())
                .limit(MAX_FOCUS_CHARS)
                .toList();
        if (limited.isEmpty()) {
            return;
        }
        advice.append("建议重点练习：").append(String.join("、", limited)).append("。");
    }

    private static void appendText(StringBuilder advice, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String sentence = text.strip();
        advice.append(sentence);
        if (!sentence.endsWith("。")) {
            advice.append("。");
        }
    }

    private static void appendMode(StringBuilder advice, String suggestedMode) {
        if (suggestedMode == null || suggestedMode.isBlank()) {
            return;
        }
        String label = MODE_LABELS.get(suggestedMode.strip().toLowerCase(Locale.ROOT));
        if (label != null) {
            advice.append("可以优先尝试「").append(label).append("」模式。");
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
