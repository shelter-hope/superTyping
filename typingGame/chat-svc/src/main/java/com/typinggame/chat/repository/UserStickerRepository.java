package com.typinggame.chat.repository;

import com.typinggame.chat.entity.UserSticker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserStickerRepository extends JpaRepository<UserSticker, Integer> {
    List<UserSticker> findByUserIdOrderBySortOrderAscIdAsc(Integer userId);

    java.util.Optional<UserSticker> findByIdAndUserId(Integer id, Integer userId);

    /** 账号注销：删除该用户自定义表情。 */
    void deleteByUserId(Integer userId);
}
