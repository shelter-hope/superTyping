package com.typinggame.game.support.config;

/**
 * 配置生效层级：统一按「用户 → 模式 → 平台 → 内置默认」由高到低覆盖。
 *
 * <p>对外展示与排障时直接使用枚举名，避免各处自定义来源字符串。
 */
public enum ConfigLayer {
    USER,
    MODE,
    PLATFORM,
    DEFAULT
}
