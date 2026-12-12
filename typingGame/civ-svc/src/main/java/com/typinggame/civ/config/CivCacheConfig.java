package com.typinggame.civ.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 开启文明树快照缓存（application.yml 显式指定 spring.cache.type=simple，走 ConcurrentMap）：
 * 内容启动后只读、仅在灌种子时变化，缓存可让高频首屏拉取免于反复全表扫描；
 * 不能依赖默认自动配置——Redis starter 在 classpath 时会被替换为 Redis 缓存并因 JDK 序列化失败。
 */
@Configuration
@EnableCaching
public class CivCacheConfig {
}
