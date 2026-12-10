package com.typinggame.civ.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.util.Date;

/**
 * 文明树种子版本记录：主键即种子版本号，用于多实例启动时互斥灌库与追溯已灌内容版本。
 */
@Data
@Entity
@Table(name = "civ_seed_meta")
public class CivSeedMeta {

    @Id
    @Column(name = "seed_version", length = 64, nullable = false)
    private String seedVersion;

    @Column(name = "applied_at", nullable = false)
    private Date appliedAt;
}
