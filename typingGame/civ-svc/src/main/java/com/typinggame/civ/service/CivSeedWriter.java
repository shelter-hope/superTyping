package com.typinggame.civ.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.civ.entity.CivDomain;
import com.typinggame.civ.entity.CivEra;
import com.typinggame.civ.entity.CivSeedMeta;
import com.typinggame.civ.entity.CivTechNode;
import com.typinggame.civ.repository.CivDomainRepository;
import com.typinggame.civ.repository.CivEraRepository;
import com.typinggame.civ.repository.CivSeedMetaRepository;
import com.typinggame.civ.repository.CivTechNodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 文明树种子写入器：先插版本行再写三表，全程单事务。
 * 版本行主键是并发互斥点——多实例同时启动时，只有一个能插入成功；
 * 其余实例在 flush 时收到唯一键冲突并整体回滚，由调用方记录后跳过。
 */
@Service
public class CivSeedWriter {

    private static final Logger log = LoggerFactory.getLogger(CivSeedWriter.class);

    private final CivSeedMetaRepository seedMetaRepository;
    private final CivEraRepository eraRepository;
    private final CivDomainRepository domainRepository;
    private final CivTechNodeRepository nodeRepository;
    private final ObjectMapper objectMapper;

    public CivSeedWriter(CivSeedMetaRepository seedMetaRepository,
                         CivEraRepository eraRepository,
                         CivDomainRepository domainRepository,
                         CivTechNodeRepository nodeRepository,
                         ObjectMapper objectMapper) {
        this.seedMetaRepository = seedMetaRepository;
        this.eraRepository = eraRepository;
        this.domainRepository = domainRepository;
        this.nodeRepository = nodeRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 版本未灌过才写入；已灌（含其他实例刚写入）直接返回，不覆盖人工修订。
     * 事务提交前的唯一键冲突会回滚本次全部写入，调用方负责降级。
     */
    @Transactional
    public void writeIfAbsent(String seedVersion, CivSeedData seed) {
        if (seedMetaRepository.existsById(seedVersion)) {
            log.info("文明树种子版本 {} 已存在，跳过灌库", seedVersion);
            return;
        }
        CivSeedMeta meta = new CivSeedMeta();
        meta.setSeedVersion(seedVersion);
        meta.setAppliedAt(new Date());
        // 先落版本行并获得唯一键锁，确保并发实例中只有一个能继续写三表
        seedMetaRepository.saveAndFlush(meta);

        Map<String, List<String>> prerequisites = seed.prerequisites() == null ? Map.of() : seed.prerequisites();
        eraRepository.saveAll(seed.eras().stream().map(this::toEraEntity).toList());
        domainRepository.saveAll(seed.domains().stream().map(this::toDomainEntity).toList());
        nodeRepository.saveAll(seed.nodes().stream()
                .map(node -> toNodeEntity(node, prerequisites.getOrDefault(node.id(), List.of())))
                .toList());
        log.info("文明树种子 {} 已写入：{} 个时代 / {} 个领域 / {} 个节点", seedVersion,
                seed.eras().size(), seed.domains().size(), seed.nodes().size());
    }

    private CivEra toEraEntity(CivSeedData.EraSeed seed) {
        CivEra era = new CivEra();
        era.setId(seed.id());
        era.setName(seed.name());
        era.setStartYear(seed.startYear());
        era.setEndYear(seed.endYear());
        era.setSummary(seed.summary());
        era.setColor(seed.color());
        era.setSortOrder(seed.sortOrder());
        return era;
    }

    private CivDomain toDomainEntity(CivSeedData.DomainSeed seed) {
        CivDomain domain = new CivDomain();
        domain.setId(seed.id());
        domain.setName(seed.name());
        domain.setDescription(seed.description());
        domain.setColor(seed.color());
        domain.setSortOrder(seed.sortOrder());
        return domain;
    }

    private CivTechNode toNodeEntity(CivSeedData.NodeSeed seed, List<String> prerequisiteIds) {
        CivTechNode node = new CivTechNode();
        node.setId(seed.id());
        node.setEraId(seed.eraId());
        node.setDomainId(seed.domainId());
        node.setParentId(seed.parentId());
        node.setName(seed.name());
        node.setYearLabel(seed.yearLabel());
        node.setYearValue(seed.yearValue());
        node.setSummary(seed.summary());
        node.setPrinciple(seed.principle());
        node.setNecessity(seed.necessity());
        node.setImpact(seed.impact());
        node.setMaterialsJson(writeJson(seed.materials()));
        node.setTagsJson(writeJson(seed.tags()));
        node.setPrerequisitesJson(writeJson(prerequisiteIds));
        node.setSortOrder(seed.sortOrder());
        return node;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Collections.emptyList() : value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("文明树节点 JSON 序列化失败", ex);
        }
    }
}
