package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface UserGameModeConfigRepository extends JpaRepository<UserGameModeConfig, Integer>, JpaSpecificationExecutor<UserGameModeConfig> {

    /** 账号注销：删除该用户模式配置。 */
    void deleteByUserId(Integer userId);
}
