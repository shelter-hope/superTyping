package com.typinggame.game.domain.stats.repository;

import com.typinggame.game.domain.stats.entity.KeyConfusion;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface KeyConfusionRepository extends JpaRepository<KeyConfusion, Long> {
    Optional<KeyConfusion> findByUserIdAndExpectedCharAndTypedChar(Integer userId, String expectedChar, String typedChar);

    List<KeyConfusion> findByUserIdOrderByConfusionCountDesc(Integer userId, Pageable pageable);

    long countByUserId(Integer userId);

    /** 账号注销：删除该用户键位混淆统计。 */
    void deleteByUserId(Integer userId);
}
