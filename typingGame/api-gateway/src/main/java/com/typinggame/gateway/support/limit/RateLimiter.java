package com.typinggame.gateway.support.limit;

import reactor.core.publisher.Mono;

/**
 * 网关限流端口：按维度（IP / 用户）判定本次请求是否放行。
 * 返回 false 由调用方转换为 429；实现需自行决定基础设施故障时的降级策略，
 * 且不得把限流 key（令牌摘要等）写入日志。
 */
public interface RateLimiter {

    /**
     * @param key       已归一化的限流标识（IP 或令牌摘要），不得为原始令牌
     * @param nowMillis 当前毫秒时间，用于划分固定窗口
     */
    Mono<Boolean> allow(String key, long nowMillis);
}
