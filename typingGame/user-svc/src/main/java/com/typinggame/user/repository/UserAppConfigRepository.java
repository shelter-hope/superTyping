package com.typinggame.user.repository;

import com.typinggame.user.entity.UserAppConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserAppConfigRepository extends JpaRepository<UserAppConfig, Integer>, JpaSpecificationExecutor<UserAppConfig> {

    Optional<UserAppConfig> findByUserId(Integer userId);

    /** 注册补偿删除使用：清理 initForNewUser 写入的应用偏好行（须在事务内调用）。 */
    void deleteByUserId(Integer userId);
}