package com.typinggame.game.domain.model.repository;

import com.typinggame.game.domain.model.entity.ModelInitParams;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ModelInitParamsRepository extends JpaRepository<ModelInitParams, Integer> {
    List<ModelInitParams> findByGameMode(String gameMode);
}
