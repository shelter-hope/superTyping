package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserGameModeConfigRepository extends JpaRepository<UserGameModeConfig, Integer>, JpaSpecificationExecutor<UserGameModeConfig> {

    /** 生效配置解析：读取用户在指定模式的个性化覆盖。 */
    Optional<UserGameModeConfig> findByUserIdAndModeName(Integer userId, String modeName);

    /** 账号注销：删除该用户模式配置。 */
    void deleteByUserId(Integer userId);
}
