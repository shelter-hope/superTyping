package com.typinggame.user.repository;

import com.typinggame.user.entity.UserInfoSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface UserInfoSnapshotRepository extends JpaRepository<UserInfoSnapshot, Integer>, JpaSpecificationExecutor<UserInfoSnapshot> {

    /** 账号注销：清理该用户历史快照。 */
    void deleteByUserId(Integer userId);
}
