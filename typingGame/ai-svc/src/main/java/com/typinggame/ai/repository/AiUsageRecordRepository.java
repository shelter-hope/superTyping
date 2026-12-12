package com.typinggame.ai.repository;

import com.typinggame.ai.entity.AiUsageRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 用量记录仓储。聚合走 MySQL 原生分组，避免把明细全量读进内存。
 */
public interface AiUsageRecordRepository extends JpaRepository<AiUsageRecord, Long> {

    @Query(value = """
            SELECT DATE(create_time) AS usage_day,
                   provider,
                   model,
                   COUNT(*) AS calls,
                   COALESCE(SUM(served), 0) AS served_calls,
                   COALESCE(SUM(CASE WHEN input_tokens IS NULL OR output_tokens IS NULL THEN 1 ELSE 0 END), 0) AS unknown_usage_calls,
                   COALESCE(SUM(CASE WHEN input_tokens IS NOT NULL AND output_tokens IS NOT NULL AND estimated_cost IS NULL THEN 1 ELSE 0 END), 0) AS unpriced_calls,
                   COALESCE(SUM(input_tokens), 0) AS input_tokens,
                   COALESCE(SUM(output_tokens), 0) AS output_tokens,
                   SUM(estimated_cost) AS estimated_cost
            FROM ai_usage_record
            WHERE create_time >= :since
            GROUP BY DATE(create_time), provider, model
            ORDER BY usage_day DESC, provider, model
            """, nativeQuery = true)
    List<AiUsageDailyRow> aggregateDaily(@Param("since") LocalDateTime since);
}
