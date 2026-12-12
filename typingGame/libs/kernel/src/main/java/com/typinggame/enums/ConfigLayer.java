package com.typinggame.enums;

/**
 * 配置生效层级统一契约：按「用户 → 模式 → 平台 → 内置默认」由高到低覆盖。
 *
 * <p>对外展示与排障直接使用枚举名，禁止各服务自定义来源字符串；新增层级需同时
 * 更新生效配置读取顺序与管理端说明。
 */
public enum ConfigLayer {
    USER,
    MODE,
    PLATFORM,
    DEFAULT
}
