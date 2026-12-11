package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.StringParent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StringParentRepository extends JpaRepository<StringParent, Integer>, JpaSpecificationExecutor<StringParent> {
    Optional<StringParent> findByUserId(Integer userId);

    /** 账号注销：删除该用户父本字符串记录。 */
    void deleteByUserId(Integer userId);
}
