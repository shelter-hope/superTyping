package com.typinggame.game.domain.model.repository;

import com.typinggame.game.domain.model.entity.UserModelParams;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserModelParamsRepository extends JpaRepository<UserModelParams, Integer>, JpaSpecificationExecutor<UserModelParams> {

    Optional<UserModelParams> findByUserIdAndGameMode(Integer userId, String gameMode);
}