package com.typinggame.game.domain.model.repository;

import com.typinggame.game.domain.model.entity.ModelConstant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ModelConstantRepository extends JpaRepository<ModelConstant, Integer> {
}
