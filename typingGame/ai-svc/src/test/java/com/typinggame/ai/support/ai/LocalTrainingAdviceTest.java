package com.typinggame.ai.support.ai;

import com.typinggame.dto.ai.AiTrainingSummaryDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 本地规则建议只消费摘要字段，不依赖 Spring 容器。 */
class LocalTrainingAdviceTest {

    @Test
    void fallsBackToGenericAdviceWhenSummaryMissing() {
        String advice = LocalTrainingAdvice.compose(null);

        assertThat(advice).startsWith(LocalTrainingAdvice.PREFIX);
        assertThat(advice).contains(LocalTrainingAdvice.GENERIC);
    }

    @Test
    void fallsBackToGenericAdviceWhenSummaryHasNoUsableFields() {
        String advice = LocalTrainingAdvice.compose(new AiTrainingSummaryDTO());

        assertThat(advice).contains(LocalTrainingAdvice.GENERIC);
    }

    @Test
    void composesPerformanceFocusAndModeFromSummary() {
        AiTrainingSummaryDTO summary = AiTrainingSummaryDTO.builder()
                .recentAccuracy(93.456)
                .recentSpeed(168.04)
                .focusChars(List.of("a", "b", "c"))
                .errorComparisonSummary("本周错误数比上周少 12 个")
                .suggestedMode("endless")
                .build();

        String advice = LocalTrainingAdvice.compose(summary);

        assertThat(advice).contains("平均准确率 93.5%", "平均速度 168.0 字符/分钟");
        assertThat(advice).contains("建议重点练习：a、b、c。");
        assertThat(advice).contains("本周错误数比上周少 12 个。");
        assertThat(advice).contains("「无尽适应」模式");
        assertThat(advice).doesNotContain(LocalTrainingAdvice.GENERIC);
    }

    @Test
    void limitsFocusCharsAndIgnoresUnknownMode() {
        AiTrainingSummaryDTO summary = AiTrainingSummaryDTO.builder()
                .focusChars(List.of("a", " ", "b", "c", "d", "e", "f"))
                .suggestedMode("unknown-mode")
                .build();

        String advice = LocalTrainingAdvice.compose(summary);

        assertThat(advice).contains("建议重点练习：a、b、c、d、e。");
        assertThat(advice).doesNotContain("f、");
        assertThat(advice).doesNotContain("unknown-mode");
    }
}
