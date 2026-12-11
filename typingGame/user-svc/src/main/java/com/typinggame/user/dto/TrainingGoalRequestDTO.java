package com.typinggame.user.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 训练目标设置入参：周期 + 目标对局数 + 可选目标准确率（百分比 0–100）。
 */
@Data
public class TrainingGoalRequestDTO {

    @NotBlank(message = "周期类型不能为空")
    @Pattern(regexp = "WEEK|MONTH", message = "周期类型仅支持 WEEK 或 MONTH")
    private String periodType;

    @NotNull(message = "目标对局数不能为空")
    @Min(value = 1, message = "目标对局数至少为 1")
    @Max(value = 1000, message = "目标对局数不能超过 1000")
    private Integer targetGames;

    @DecimalMin(value = "0.0", message = "目标准确率不能低于 0")
    @DecimalMax(value = "100.0", message = "目标准确率不能高于 100")
    private BigDecimal targetAccuracy;
}
