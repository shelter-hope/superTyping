package com.typinggame.game.domain.game.service.rule;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.typinggame.game.domain.game.entity.GameRuleConfig;
import com.typinggame.game.domain.game.repository.GameRuleConfigRepository;
import com.typinggame.game.support.rule.RuleConfigInvalidationPublisher;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 领域服务接口。
 */
@Service
public class RuleConfigService implements RuleConfigProvider {
    public static final String DIFFICULTY = "difficulty";
    public static final String GENETIC = "genetic";

    private static final Logger log = LoggerFactory.getLogger(RuleConfigService.class);

    private final GameRuleConfigRepository repository;
    private final ObjectMapper objectMapper;
    private final RuleConfigInvalidationPublisher invalidationPublisher;
    private final Cache<String, ActiveRule> cache = Caffeine.newBuilder().maximumSize(16).build();
    /** 灰度候选缓存：命中后不再每轮查库；发布/调整灰度时整体失效。 */
    private final Cache<String, List<GrayCandidate>> grayCache = Caffeine.newBuilder().maximumSize(16).build();

    public RuleConfigService(GameRuleConfigRepository repository, ObjectMapper objectMapper,
                             RuleConfigInvalidationPublisher invalidationPublisher) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.invalidationPublisher = invalidationPublisher;
    }

    @PostConstruct
    public void preload() {
        activeDifficulty();
        activeGenetic();
    }

    @Override
    public DifficultyRule activeDifficulty() {
        ActiveRule active = load(DIFFICULTY, DifficultyRule.class, new DifficultyRule());
        return (DifficultyRule) active.payload();
    }

    @Override
    public GeneticRule activeGenetic() {
        ActiveRule active = load(GENETIC, GeneticRule.class, new GeneticRule());
        return (GeneticRule) active.payload();
    }

    @Override
    public DifficultyRule difficultyFor(Integer userId) {
        return (DifficultyRule) resolve(DIFFICULTY, DifficultyRule.class, new DifficultyRule(), userId).payload();
    }

    @Override
    public GeneticRule geneticFor(Integer userId) {
        return (GeneticRule) resolve(GENETIC, GeneticRule.class, new GeneticRule(), userId).payload();
    }

    @Override
    public int difficultyVersionFor(Integer userId) {
        return resolve(DIFFICULTY, DifficultyRule.class, new DifficultyRule(), userId).version();
    }

    @Override
    public int geneticVersionFor(Integer userId) {
        return resolve(GENETIC, GeneticRule.class, new GeneticRule(), userId).version();
    }

    @Override
    public int difficultyVersion() {
        return load(DIFFICULTY, DifficultyRule.class, new DifficultyRule()).version();
    }

    @Override
    public int geneticVersion() {
        return load(GENETIC, GeneticRule.class, new GeneticRule()).version();
    }

    public Map<String, Object> activeView(String key) {
        ActiveRule active = loadChecked(key);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("ruleKey", key);
        view.put("version", active.version());
        view.put("status", active.version() == 0 ? "default" : "active");
        view.put("payload", active.payload());
        return view;
    }

    public List<Map<String, Object>> versions(String key) {
        requireKey(key);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (GameRuleConfig config : repository.findByRuleKeyOrderByVersionDesc(key)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", config.getVersion());
            row.put("status", config.getStatus());
            row.put("updateId", config.getUpdateId());
            row.put("updateTime", config.getUpdateTime());
            row.put("grayPercent", config.getGrayPercent() == null ? 0 : config.getGrayPercent());
            row.put("grayUserIds", new ArrayList<>(parseUserIds(config.getGrayUserIds())));
            row.put("payload", read(config.getPayload(), payloadType(key)));
            rows.add(row);
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveDraft(String key, Object payload, Integer userId) {
        Object mergedPayload = mergeWithBase(key, payload);
        Object parsed = parseAndValidate(key, mergedPayload);
        int next = repository.findByRuleKeyOrderByVersionDesc(key).stream()
                .map(GameRuleConfig::getVersion)
                .findFirst()
                .orElse(0) + 1;
        GameRuleConfig row = new GameRuleConfig();
        row.setRuleKey(key);
        row.setVersion(next);
        row.setPayload(write(parsed));
        row.setStatus("draft");
        row.setGrayPercent(0);
        row.setGrayUserIds(null);
        row.setUpdateId(userId);
        row.setUpdateTime(new Date());
        repository.save(row);
        return Map.of("ruleKey", key, "version", next, "status", "draft");
    }

    /**
     * 将请求字段覆盖到当前生效（或最新）规则上，避免前端漏传字段冲掉已有配置。
     */
    @SuppressWarnings("unchecked")
    private Object mergeWithBase(String key, Object payload) {
        requireKey(key);
        Map<String, Object> incoming = objectMapper.convertValue(payload == null ? Map.of() : payload, Map.class);
        Object base = latestPayloadOrDefault(key);
        Map<String, Object> merged = new LinkedHashMap<>(objectMapper.convertValue(base, Map.class));
        for (Map.Entry<String, Object> entry : incoming.entrySet()) {
            if (entry.getValue() != null) {
                merged.put(entry.getKey(), entry.getValue());
            }
        }
        return merged;
    }

    private Object latestPayloadOrDefault(String key) {
        return repository.findFirstByRuleKeyAndStatusOrderByVersionDesc(key, "active")
                .or(() -> repository.findByRuleKeyOrderByVersionDesc(key).stream().findFirst())
                .map(row -> (Object) read(row.getPayload(), payloadType(key)))
                .orElseGet(() -> DIFFICULTY.equals(key) ? (Object) new DifficultyRule() : new GeneticRule());
    }

    @Transactional
    public Map<String, Object> publish(String key, int version, Integer userId) {
        requireKey(key);
        GameRuleConfig row = repository.findByRuleKeyAndVersion(key, version)
                .orElseThrow(() -> new IllegalArgumentException("规则版本不存在"));
        parseAndValidate(key, read(row.getPayload(), payloadType(key)));
        // 发布即转正：旧 active 降为 draft，目标版本清空灰度标记，保证线上只有一份全量生效规则
        for (GameRuleConfig candidate : repository.findByRuleKeyOrderByVersionDesc(key)) {
            if (candidate.getId().equals(row.getId())) {
                candidate.setStatus("active");
            } else if ("active".equals(candidate.getStatus())) {
                candidate.setStatus("draft");
            }
            candidate.setGrayPercent(0);
            candidate.setGrayUserIds(null);
            repository.save(candidate);
        }
        row.setUpdateId(userId);
        row.setUpdateTime(new Date());
        repository.save(row);
        invalidateEverywhere(key);
        log.info("rule published key={} version={}", key, version);
        return activeView(key);
    }

    /** 显式回滚：把历史版本重新发布为 active，审计语义与普通发布区分。 */
    @Transactional
    public Map<String, Object> rollback(String key, int version, Integer userId) {
        Map<String, Object> view = publish(key, version, userId);
        log.info("rule rollback key={} version={} operator={}", key, version, userId);
        return view;
    }

    /**
     * 为草稿版本开启灰度：白名单优先，其余用户按 userId 取模命中比例。
     * 同一规则同时只允许一个灰度候选，重复设置会覆盖旧候选。
     */
    @Transactional
    public Map<String, Object> configureGray(String key, int version, Integer percent, List<Integer> userIds) {
        requireKey(key);
        int ratio = percent == null ? 0 : percent;
        if (ratio < 0 || ratio > 100) {
            throw new IllegalArgumentException("灰度比例必须在 0-100 之间");
        }
        List<Integer> users = userIds == null ? List.of()
                : userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (users.size() > 500) {
            throw new IllegalArgumentException("灰度白名单最多 500 人");
        }
        GameRuleConfig target = repository.findByRuleKeyAndVersion(key, version)
                .orElseThrow(() -> new IllegalArgumentException("规则版本不存在"));
        if ("active".equals(target.getStatus())) {
            throw new IllegalArgumentException("生效版本无需灰度，请选择草稿版本");
        }
        if (ratio == 0 && users.isEmpty()) {
            return clearGray(key);
        }
        for (GameRuleConfig candidate : repository.findByRuleKeyOrderByVersionDesc(key)) {
            boolean hit = candidate.getId().equals(target.getId());
            candidate.setGrayPercent(hit ? ratio : 0);
            candidate.setGrayUserIds(hit ? join(users) : null);
            repository.save(candidate);
        }
        invalidateEverywhere(key);
        log.info("rule gray configured key={} version={} percent={} users={}", key, version, ratio, users.size());
        return grayView(key);
    }

    /** 关闭规则灰度，所有用户回到 active 版本。 */
    @Transactional
    public Map<String, Object> clearGray(String key) {
        requireKey(key);
        for (GameRuleConfig candidate : repository.findByRuleKeyOrderByVersionDesc(key)) {
            if ((candidate.getGrayPercent() != null && candidate.getGrayPercent() > 0)
                    || (candidate.getGrayUserIds() != null && !candidate.getGrayUserIds().isBlank())) {
                candidate.setGrayPercent(0);
                candidate.setGrayUserIds(null);
                repository.save(candidate);
            }
        }
        invalidateEverywhere(key);
        log.info("rule gray cleared key={}", key);
        return grayView(key);
    }

    /** 当前灰度候选视图，供管理端回显；无灰度时返回空列表。 */
    public Map<String, Object> grayView(String key) {
        requireKey(key);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (GameRuleConfig config : repository.findByRuleKeyOrderByVersionDesc(key)) {
            int percent = config.getGrayPercent() == null ? 0 : config.getGrayPercent();
            Set<Integer> users = parseUserIds(config.getGrayUserIds());
            if (percent <= 0 && users.isEmpty()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", config.getVersion());
            row.put("percent", percent);
            row.put("userIds", new ArrayList<>(users));
            rows.add(row);
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("ruleKey", key);
        view.put("grayVersions", rows);
        return view;
    }

    /** 按历史版本仿真难度曲线，便于发布前对比候选版本与当前版本。 */
    public Map<String, Object> simulateVersion(String key, int version, List<?> accuracies, List<?> speeds, int rounds) {
        requireKey(key);
        if (!DIFFICULTY.equals(key)) {
            throw new IllegalArgumentException("仅难度规则支持仿真");
        }
        GameRuleConfig row = repository.findByRuleKeyAndVersion(key, version)
                .orElseThrow(() -> new IllegalArgumentException("规则版本不存在"));
        DifficultyRule rule = read(row.getPayload(), DifficultyRule.class);
        RuleValidator.validateDifficulty(rule);
        Map<String, Object> result = simulate(rule, accuracies, speeds, rounds);
        result.put("version", version);
        result.put("activeVersion", difficultyVersion());
        return result;
    }

    public Map<String, Object> simulate(List<?> accuracies, List<?> speeds, int rounds) {
        return simulate(activeDifficulty(), accuracies, speeds, rounds);
    }

    /**
     * 用指定规则做离线仿真：管理端可以先改参数、看曲线，再决定要不要存草稿。
     * 不落库、不碰缓存。
     */
    public Map<String, Object> simulate(DifficultyRule rule, List<?> accuracies, List<?> speeds, int rounds) {
        List<Map<String, Object>> curve = new ArrayList<>();
        for (DifficultyEngine.SimulationPoint point : DifficultyEngine.simulate(rule, toDoubles(accuracies),
                toDoubles(speeds), rounds)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("round", point.round());
            row.put("accuracy", point.accuracy());
            row.put("difficulty", round4(point.difficulty()));
            row.put("monsterCount", point.monsterCount());
            row.put("normalRatio", point.normalRatio());
            row.put("attackRatio", point.attackRatio());
            row.put("evasiveRatio", point.evasiveRatio());
            row.put("smartRatio", point.smartRatio());
            curve.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", difficultyVersion());
        result.put("curve", curve);
        return result;
    }

    /** 管理端手动刷新：本实例立即回源，其他实例经广播只失效缓存、按需回源。 */
    public void refresh() {
        invalidateEverywhere(RuleConfigInvalidationPublisher.ALL);
        preload();
    }

    /**
     * 失效本地缓存：本实例规则变更后立即调用；其他实例收到 Redis 广播后同样调用。
     * ALL 表示全量失效（对应管理端手动刷新），未知键直接忽略，避免脏消息反复打库。
     */
    public void evict(String key) {
        if (RuleConfigInvalidationPublisher.ALL.equals(key)) {
            cache.invalidateAll();
            grayCache.invalidateAll();
            return;
        }
        if (!DIFFICULTY.equals(key) && !GENETIC.equals(key)) {
            log.warn("rule invalidation ignored unknown key={}", key);
            return;
        }
        cache.invalidate(key);
        grayCache.invalidate(key);
    }

    /**
     * 本实例先失效缓存，保证发布后管理端回显读到新版本；
     * 广播必须等事务提交后再发，否则其他实例会按旧快照回填缓存，造成长期脏读。
     */
    private void invalidateEverywhere(String key) {
        evict(key);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(key);
                    invalidationPublisher.publish(key);
                }
            });
            return;
        }
        invalidationPublisher.publish(key);
    }

    private ActiveRule loadChecked(String key) {
        requireKey(key);
        return key.equals(DIFFICULTY)
                ? load(DIFFICULTY, DifficultyRule.class, new DifficultyRule())
                : load(GENETIC, GeneticRule.class, new GeneticRule());
    }

    /**
     * 灰度路由：白名单命中优先，其次按 userId 稳定取模落在比例内；未命中回落 active。
     * 灰度配置损坏时只记告警并跳过该候选，绝不阻断对局主流程。
     */
    @SuppressWarnings("unchecked")
    private ActiveRule resolve(String key, Class<?> type, Object fallback, Integer userId) {
        Class<Object> payloadType = (Class<Object>) type;
        ActiveRule active = load(key, payloadType, fallback);
        if (userId == null) {
            return active;
        }
        for (GrayCandidate candidate : grayRules(key, type)) {
            boolean whitelisted = candidate.userIds().contains(userId);
            boolean sampled = candidate.percent() > 0 && Math.floorMod(userId, 100) < candidate.percent();
            if (whitelisted || sampled) {
                log.info("rule gray hit key={} version={} userId={}", key, candidate.version(), userId);
                return new ActiveRule(candidate.version(), candidate.payload());
            }
        }
        return active;
    }

    private List<GrayCandidate> grayRules(String key, Class<?> type) {
        return grayCache.get(key, ignored -> {
            List<GrayCandidate> candidates = new ArrayList<>();
            for (GameRuleConfig row : repository.findByRuleKeyOrderByVersionDesc(key)) {
                int percent = row.getGrayPercent() == null ? 0 : row.getGrayPercent();
                Set<Integer> users = parseUserIds(row.getGrayUserIds());
                if (percent <= 0 && users.isEmpty()) {
                    continue;
                }
                try {
                    Object payload = read(row.getPayload(), type);
                    validatePayload(payload);
                    candidates.add(new GrayCandidate(row.getVersion(), payload, percent, users));
                } catch (Exception exception) {
                    log.warn("rule gray ignored key={} version={} reason={}",
                            key, row.getVersion(), exception.getMessage());
                }
            }
            return candidates;
        });
    }

    private void validatePayload(Object payload) {
        if (payload instanceof DifficultyRule difficulty) {
            RuleValidator.validateDifficulty(difficulty);
        }
        if (payload instanceof GeneticRule genetic) {
            RuleValidator.validateGenetic(genetic);
        }
    }

    private <T> ActiveRule load(String key, Class<T> type, T fallback) {
        return cache.get(key, ignored -> {
            try {
                return repository.findFirstByRuleKeyAndStatusOrderByVersionDesc(key, "active")
                        .map(row -> {
                            T payload = read(row.getPayload(), type);
                            validatePayload(payload);
                            log.info("rule hit key={} version={} source=db", key, row.getVersion());
                            return new ActiveRule(row.getVersion(), payload);
                        })
                        .orElseGet(() -> {
                            log.info("rule hit key={} version=0 source=default", key);
                            return new ActiveRule(0, fallback);
                        });
            } catch (Exception exception) {
                log.warn("rule fallback key={} reason={}", key, exception.getMessage());
                return new ActiveRule(0, fallback);
            }
        });
    }

    private Object parseAndValidate(String key, Object payload) {
        requireKey(key);
        if (DIFFICULTY.equals(key)) {
            DifficultyRule rule = objectMapper.convertValue(payload, DifficultyRule.class);
            RuleValidator.validateDifficulty(rule);
            return rule;
        }
        GeneticRule rule = objectMapper.convertValue(payload, GeneticRule.class);
        RuleValidator.validateGenetic(rule);
        return rule;
    }

    private Class<?> payloadType(String key) {
        return DIFFICULTY.equals(key) ? DifficultyRule.class : GeneticRule.class;
    }

    private void requireKey(String key) {
        if (!DIFFICULTY.equals(key) && !GENETIC.equals(key)) {
            throw new IllegalArgumentException("未知规则: " + key);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception exception) {
            throw new IllegalArgumentException("规则 JSON 无法解析", exception);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException("规则 JSON 无法保存", exception);
        }
    }

    /** 白名单字符串解析；脏数据直接跳过，避免单个非法 ID 影响整体灰度。 */
    private static Set<Integer> parseUserIds(String raw) {
        Set<Integer> userIds = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return userIds;
        }
        for (String part : raw.split(",")) {
            try {
                userIds.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非数字片段
            }
        }
        return userIds;
    }

    private static String join(List<Integer> userIds) {
        return userIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    private static List<Double> toDoubles(List<?> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<Double> numbers = new ArrayList<>(values.size());
        for (Object value : values) {
            if (value instanceof Number number) {
                numbers.add(number.doubleValue());
            }
        }
        return numbers;
    }

    private static double round4(double value) {
        return Math.round(value * 10000d) / 10000d;
    }

    private record ActiveRule(int version, Object payload) {
    }

    /** 灰度候选：版本、参数、比例与白名单快照，缓存后按请求用户逐次匹配。 */
    private record GrayCandidate(int version, Object payload, int percent, Set<Integer> userIds) {
    }
}
