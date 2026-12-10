package com.typinggame.civ.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * 技术节点：文明树上的一个知识点。
 * materials / tags / prerequisites 以 JSON 字符串落库，避免为展示型数据额外建关联表；
 * parentId 表达主依赖方向（布局主干），prerequisitesJson 表达跨领域学科复合关系。
 */
@Data
@Entity
@Table(name = "civ_tech_node")
public class CivTechNode {
    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "era_id", nullable = false, length = 32)
    private String eraId;

    @Column(name = "domain_id", nullable = false, length = 32)
    private String domainId;

    @Column(name = "parent_id", length = 64)
    private String parentId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "year_label", nullable = false, length = 64)
    private String yearLabel;

    @Column(name = "year_value", nullable = false)
    private Integer yearValue;

    @Column(length = 1000)
    private String summary;

    @Column(columnDefinition = "text")
    private String principle;

    @Column(columnDefinition = "text")
    private String necessity;

    @Column(columnDefinition = "text")
    private String impact;

    @Column(name = "materials_json", columnDefinition = "json")
    private String materialsJson;

    @Column(name = "tags_json", columnDefinition = "json")
    private String tagsJson;

    @Column(name = "prerequisites_json", columnDefinition = "json")
    private String prerequisitesJson;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;
}
