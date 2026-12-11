package com.typinggame.chat.repository;

import com.typinggame.chat.entity.ChatGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatGroupRepository extends JpaRepository<ChatGroup, Integer> {

    /** 账号注销：找出该用户作为群主的群，用于转让或解散。 */
    java.util.List<ChatGroup> findByOwnerId(Integer ownerId);
}
