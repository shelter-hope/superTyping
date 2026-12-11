package com.typinggame.game.domain.game.service.rule;

public interface RuleConfigProvider {
    DifficultyRule activeDifficulty();

    GeneticRule activeGenetic();

    int difficultyVersion();

    int geneticVersion();

    /**
     * 按用户解析生效难度规则：优先命中该用户的灰度版本，否则回落到 active。
     * 默认实现忽略用户，便于测试桩与降级场景沿用全局规则。
     */
    default DifficultyRule difficultyFor(Integer userId) {
        return activeDifficulty();
    }

    /** 按用户解析生效遗传规则，语义与 {@link #difficultyFor(Integer)} 一致。 */
    default GeneticRule geneticFor(Integer userId) {
        return activeGenetic();
    }

    /** 与 {@link #difficultyFor(Integer)} 命中版本保持一致，便于日志与公式版本记录。 */
    default int difficultyVersionFor(Integer userId) {
        return difficultyVersion();
    }

    default int geneticVersionFor(Integer userId) {
        return geneticVersion();
    }

    RuleConfigProvider DEFAULTS = new RuleConfigProvider() {
        @Override
        public DifficultyRule activeDifficulty() {
            return new DifficultyRule();
        }

        @Override
        public GeneticRule activeGenetic() {
            return new GeneticRule();
        }

        @Override
        public int difficultyVersion() {
            return 0;
        }

        @Override
        public int geneticVersion() {
            return 0;
        }
    };
}
