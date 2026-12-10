package com.typinggame.civ.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * 技术领域：文明树的分支方向（能量、材料、信息、生命等）。
 */
@Data
@Entity
@Table(name = "civ_domain")
public class CivDomain {
    @Id
    @Column(length = 32)
    private String id;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, length = 16)
    private String color;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;
}
