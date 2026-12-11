package com.typinggame.ai.support.ai;

/**
 * AI 供应商调用的技术失败（网络不可达、超时、非 2xx、响应无法解析）。
 * 仅用于适配层内部传递，由 {@link AiCompletionGateway} 捕获并切换备用供应商，
 * 不直接暴露给业务层或前端。
 */
public class AiProviderException extends RuntimeException {

    public AiProviderException(String message) {
        super(message);
    }

    public AiProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
