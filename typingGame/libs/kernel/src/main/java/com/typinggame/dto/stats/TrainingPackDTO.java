package com.typinggame.dto.stats;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 专项训练包：把近期准确率、速度与易错字符整理成 3 节可执行的训练计划。
 * 仅做确定性派生，不持久化；同一份近期数据重复请求结果一致，便于前端直接展示与启动。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainingPackDTO {

    /** 目标类型：BASELINE（无数据起步）/ ACCURACY / SPEED / CONSISTENCY */
    private String goalType;
    private String title;
    /** 生成依据：近期指标与重点字符 */
    private String summary;
    private String suggestedMode;
    private List<String> focusChars;
    /** 三节合计目标局数 */
    private Integer targetGames;
    private List<Session> sessions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Session {
        private Integer index;
        private String title;
        private String description;
        private Integer targetGames;
        private Double targetAccuracy;
        /** 本节重点字符；无重点字符时为空列表 */
        private List<String> focusChars;
    }
}
