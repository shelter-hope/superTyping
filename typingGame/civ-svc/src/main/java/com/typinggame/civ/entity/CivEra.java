package com.typinggame.civ.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * 时代：时间轴的纵向分段，用于把节点归入连续的历史阶段。
 * 年份允许为负（公元前），仅作展示与排序依据。
 */
@Data
@Entity
@Table(name = "civ_era")
public class CivEra {
    @Id
    @Column(length = 32)
    private String id;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(name = "start_year", nullable = false)
    private Integer startYear;

    @Column(name = "end_year", nullable = false)
    private Integer endYear;

    @Column(length = 500)
    private String summary;

    @Column(nullable = false, length = 16)
    private String color;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;
}
