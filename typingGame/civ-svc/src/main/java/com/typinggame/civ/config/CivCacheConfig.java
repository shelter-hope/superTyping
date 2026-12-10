package com.typinggame.civ.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 开启文明树快照缓存（默认 ConcurrentMap）：内容启动后只读、仅在灌种子时变化，
 * 缓存可让高频首屏拉取免于反复全表扫描；ensureSeed 负责失效，重启亦可重建。
 */
@Configuration
@EnableCaching
public class CivCacheConfig {
}
