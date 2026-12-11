package com.typinggame.game.domain.stats.service;

import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

/**
 * 领域服务接口。
 */
public interface CharacterStatsService {
    void batchUpdate(Integer userId, CharacterStatsBatchUpdateDTO batchDTO);

    List<CharacterStats> getUserStats(Integer userId);

    List<CharacterStats> getWeakChars(Integer userId, int limit);

    List<CharacterStats> getLowAccuracyChars(Integer userId, int limit);

    /** 管理端按条件分页查询字符统计（record 域清理/查询数据时经此接口）。 */
    Page<CharacterStats> findAll(Specification<CharacterStats> specification, Pageable pageable);

    /** 删除某用户的全部字符统计，用于管理端清理用户数据。 */
    void deleteByUserId(Integer userId);
}
