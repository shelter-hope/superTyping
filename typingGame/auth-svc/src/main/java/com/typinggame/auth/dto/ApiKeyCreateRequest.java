package com.typinggame.auth.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 管理端创建 API Key 的入参：归属用户由管理员显式指定（用于对外集成账号）。
 * scopes 为空表示授予全部可用范围；expireDays 为空表示长期有效。
 */
@Data
public class ApiKeyCreateRequest {

    @NotNull(message = "归属用户不能为空")
    private Integer userId;

    @NotBlank(message = "密钥名称不能为空")
    @Size(min = 2, max = 64, message = "密钥名称长度必须在2-64个字符之间")
    private String name;

    private List<String> scopes;

    @Min(value = 1, message = "有效期至少 1 天")
    @Max(value = 365, message = "有效期最多 365 天")
    private Integer expireDays;

    /** 每日调用配额（Asia/Shanghai 自然日）；为空或 0 表示不限额。 */
    @Min(value = 0, message = "每日配额不能为负数")
    @Max(value = 10_000_000, message = "每日配额上限为 1000 万次")
    private Long dailyQuota;
}
