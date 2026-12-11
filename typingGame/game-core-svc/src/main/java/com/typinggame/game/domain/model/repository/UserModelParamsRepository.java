package com.typinggame.game.domain.model.repository;

import com.typinggame.game.domain.model.entity.UserModelParams;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserModelParamsRepository extends JpaRepository<UserModelParams, Integer>, JpaSpecificationExecutor<UserModelParams> {

    Optional<UserModelParams> findByUserIdAndGameMode(Integer userId, String gameMode);

    /** 账号注销：删除该用户自适应模型参数。 */
    void deleteByUserId(Integer userId);
}