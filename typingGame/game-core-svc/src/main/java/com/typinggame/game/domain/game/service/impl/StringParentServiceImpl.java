package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.game.repository.StringParentRepository;
import com.typinggame.game.domain.game.service.StringParentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 字符串父代门面实现：直接委托本域仓储。
 */
@Service
public class StringParentServiceImpl implements StringParentService {

    private final StringParentRepository stringParentRepository;

    public StringParentServiceImpl(StringParentRepository stringParentRepository) {
        this.stringParentRepository = stringParentRepository;
    }

    @Override
    public Optional<StringParent> findByUserId(Integer userId) {
        return stringParentRepository.findByUserId(userId);
    }

    @Override
    public StringParent save(StringParent parent) {
        return stringParentRepository.save(parent);
    }

    @Override
    public Page<StringParent> findAll(Specification<StringParent> specification, Pageable pageable) {
        return stringParentRepository.findAll(specification, pageable);
    }
}
