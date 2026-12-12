package com.typinggame.ai.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.util.Date;

/**
 * AI 调用用量记录：每次 LLM 调用一行，供后台按日/供应商聚合成本。
 *
 * <p>tokens 与预估费用允许为空：供应商未返回 usage 或未配置单价时保持空值，
 * 由查询侧标注「用量未知 / 未定价」，禁止用估算值填充。
 */
@Data
@Entity
@Table(name = "ai_usage_record")
public class AiUsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "conversation_id")
    private Integer conversationId;

    @Column(name = "provider", nullable = false, length = 32)
    private String provider;

    @Column(name = "model", length = 64)
    private String model;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "estimated_cost", precision = 12, scale = 6)
    private BigDecimal estimatedCost;

    @Column(name = "served", nullable = false)
    private Boolean served;

    @CreationTimestamp
    @Column(name = "create_time", nullable = false)
    private Date createTime;
}
