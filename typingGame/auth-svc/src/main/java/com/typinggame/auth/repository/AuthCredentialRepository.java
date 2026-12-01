package com.typinggame.auth.repository;

import com.typinggame.auth.entity.AuthCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 认证凭证仓储：user_id 唯一，登录/刷新/改密均按 user_id 定位凭证行。
 */
public interface AuthCredentialRepository extends JpaRepository<AuthCredential, Long> {

    Optional<AuthCredential> findByUserId(Integer userId);
}
