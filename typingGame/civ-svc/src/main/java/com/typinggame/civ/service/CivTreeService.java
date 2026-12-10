package com.typinggame.civ.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.civ.dto.CivTreeView;
import com.typinggame.civ.dto.DomainView;
import com.typinggame.civ.dto.EraView;
import com.typinggame.civ.dto.MaterialView;
import com.typinggame.civ.dto.TechNodeView;
import com.typinggame.civ.entity.CivDomain;
import com.typinggame.civ.entity.CivEra;
import com.typinggame.civ.entity.CivTechNode;
import com.typinggame.civ.repository.CivDomainRepository;
import com.typinggame.civ.repository.CivEraRepository;
import com.typinggame.civ.repository.CivTechNodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 文明树只读服务：对外输出完整时间轴快照，并在空库时灌入种子数据。
 * 内容为展示型知识数据，不提供用户写入，因此没有跨服务依赖与事务编排。
 */
@Service
public class CivTreeService {
    private static final Logger log = LoggerFactory.getLogger(CivTreeService.class);
    private static final String SEED_PATH = "seed/civ-tree.json";
    private static final TypeReference<List<MaterialView>> MATERIALS_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> TAGS_TYPE = new TypeReference<>() {
    };

    private final CivEraRepository eraRepository;
    private final CivDomainRepository domainRepository;
    private final CivTechNodeRepository nodeRepository;
    private final CivSeedWriter seedWriter;
    private final ObjectMapper objectMapper;

    public CivTreeService(CivEraRepository eraRepository,
                          CivDomainRepository domainRepository,
                          CivTechNodeRepository nodeRepository,
                          CivSeedWriter seedWriter,
                          ObjectMapper objectMapper) {
        this.eraRepository = eraRepository;
        this.domainRepository = domainRepository;
        this.nodeRepository = nodeRepository;
        this.seedWriter = seedWriter;
        this.objectMapper = objectMapper;
    }

    /**
     * 返回完整文明树；节点详情随树下发，前端点击无需二次请求。
     * 内容启动后只读，快照缓存到进程内存；灌种子时由 {@link #ensureSeed()} 统一失效。
     */
    @Cacheable(cacheNames = "civTree", key = "'snapshot'")
    @Transactional(readOnly = true)
    public CivTreeView tree() {
        List<EraView> eras = eraRepository.findAllByOrderBySortOrderAsc().stream().map(this::toEraView).toList();
        List<DomainView> domains = domainRepository.findAllByOrderBySortOrderAsc().stream()
                .map(this::toDomainView).toList();
        List<TechNodeView> nodes = nodeRepository.findAllByOrderBySortOrderAsc().stream()
                .map(this::toNodeView).toList();
        return new CivTreeView(eras, domains, nodes);
    }

    /**
     * 空库时按种子文件灌库：版本行做并发互斥，只有一个实例真正写入；
     * 其余实例收到唯一键冲突后回滚并跳过，因此多实例同时启动不会重复或失败。
     */
    @CacheEvict(cacheNames = "civTree", allEntries = true)
    public void ensureSeed() {
        if (eraRepository.count() > 0) {
            return;
        }
        CivSeedData seed = readSeed();
        String seedVersion = normalizeVersion(seed.version());
        try {
            seedWriter.writeIfAbsent(seedVersion, seed);
        } catch (DataIntegrityViolationException ex) {
            // 并发实例已抢先写入同名版本（技术节点主键亦相同），本实例整体回滚即可
            log.info("文明树种子版本 {} 已由其他实例写入，本次跳过", seedVersion);
        }
    }

    private String normalizeVersion(String version) {
        return version == null || version.isBlank() ? "unversioned" : version.trim();
    }

    private CivSeedData readSeed() {
        ClassPathResource resource = new ClassPathResource(SEED_PATH);
        try (InputStream input = resource.getInputStream()) {
            return objectMapper.readValue(input, CivSeedData.class);
        } catch (IOException ex) {
            throw new IllegalStateException("读取文明树种子文件失败: " + SEED_PATH, ex);
        }
    }

    private EraView toEraView(CivEra era) {
        return new EraView(era.getId(), era.getName(), era.getStartYear(), era.getEndYear(),
                era.getSummary(), era.getColor(), era.getSortOrder());
    }

    private DomainView toDomainView(CivDomain domain) {
        return new DomainView(domain.getId(), domain.getName(), domain.getDescription(),
                domain.getColor(), domain.getSortOrder());
    }

    private TechNodeView toNodeView(CivTechNode node) {
        return new TechNodeView(
                node.getId(),
                node.getEraId(),
                node.getDomainId(),
                node.getParentId(),
                node.getName(),
                node.getYearLabel(),
                node.getYearValue(),
                node.getSummary(),
                node.getPrinciple(),
                node.getNecessity(),
                node.getImpact(),
                readJson(node.getMaterialsJson(), MATERIALS_TYPE),
                readJson(node.getTagsJson(), TAGS_TYPE),
                readJson(node.getPrerequisitesJson(), TAGS_TYPE),
                node.getSortOrder()
        );
    }

    /** 单条脏数据只影响该字段展示，降级为空列表并留日志，避免整棵树不可用。 */
    private <T> List<T> readJson(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (IOException ex) {
            log.warn("文明树节点 JSON 解析失败，降级为空列表: {}", json, ex);
            return List.of();
        }
    }
}
