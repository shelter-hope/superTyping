package com.typinggame.ai.support.safety;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 未开启外部审核时的空实现：保持调用方无需判空，行为与旧版本一致。 */
@Service
@ConditionalOnProperty(name = "ai.moderation.enabled", havingValue = "false", matchIfMissing = true)
public class NoopContentModerationService implements ContentModerationService {

    @Override
    public String rejectionReason(String text) {
        return null;
    }
}
