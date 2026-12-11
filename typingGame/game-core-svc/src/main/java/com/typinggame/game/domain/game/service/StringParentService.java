package com.typinggame.game.domain.game.service;

import com.typinggame.game.domain.game.entity.StringParent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.Optional;

/**
 * 字符串父代记录的跨域门面：record 域结算后回写父代、管理端分页读取都经此接口。
 */
public interface StringParentService {

    Optional<StringParent> findByUserId(Integer userId);

    StringParent save(StringParent parent);

    Page<StringParent> findAll(Specification<StringParent> specification, Pageable pageable);
}
