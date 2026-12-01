package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.MonsterParentRelation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MonsterParentRelationRepository extends JpaRepository<MonsterParentRelation, Long> {
}
