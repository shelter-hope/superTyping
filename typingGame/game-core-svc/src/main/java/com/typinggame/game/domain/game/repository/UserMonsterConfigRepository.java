package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.UserMonsterConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface UserMonsterConfigRepository extends JpaRepository<UserMonsterConfig, Integer>, JpaSpecificationExecutor<UserMonsterConfig> {

    /** 账号注销：删除该用户怪物配置。 */
    void deleteByUserId(Integer userId);
}
