package com.typinggame.game.domain.game.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.util.Date;

@Entity
@Table(name = "game_rule_config")
@Data
public class GameRuleConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "rule_key", nullable = false, length = 64)
    private String ruleKey;
    @Column(nullable = false)
    private Integer version;
    @Column(nullable = false, columnDefinition = "json")
    private String payload;
    @Column(nullable = false, length = 16)
    private String status;
    /** 灰度比例 0-100；仅对 draft 版本生效，命中后该用户使用此版本参数。 */
    @Column(name = "gray_percent", nullable = false)
    private Integer grayPercent;
    /** 灰度白名单用户 ID，逗号分隔；优先于比例命中。 */
    @Column(name = "gray_user_ids", columnDefinition = "text")
    private String grayUserIds;
    @Column(name = "update_id")
    private Integer updateId;
    @Column(name = "update_time")
    private Date updateTime;
}
