package com.typinggame.game.domain.game.service.word;

import com.typinggame.enums.GameMode;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 按对局模式选择唯一词源策略；推荐与出题共用，避免各自复制“找不到即失败”的分支。
 */
@Component
public class WordSourceSelector {

    private final List<WordSourceStrategy> strategies;

    public WordSourceSelector(List<WordSourceStrategy> strategies) {
        this.strategies = strategies;
    }

    public WordSourceStrategy select(GameMode mode) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(mode))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未找到游戏模式词源策略: " + mode));
    }
}
