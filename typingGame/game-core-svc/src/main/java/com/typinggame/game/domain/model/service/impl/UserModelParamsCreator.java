package com.typinggame.game.domain.model.service.impl;

import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 用户模型参数首次落库的事务边界。
 *
 * 单独成 Bean 是为了让 READ_COMMITTED 语义的新事务经由 Spring 代理生效：
 * 结算主事务的首次读取可能早于并发请求提交，插入冲突后必须用新事务回读唯一键对应的行，
 * 否则在 REPEATABLE READ 快照下会读不到并发写入的数据。
 */
@Service
public class UserModelParamsCreator {

    private final UserModelParamsRepository userModelParamsRepository;

    public UserModelParamsCreator(UserModelParamsRepository userModelParamsRepository) {
        this.userModelParamsRepository = userModelParamsRepository;
    }

    /** 独立事务插入；唯一键冲突异常交由调用方在事务外捕获。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UserModelParams insert(UserModelParams params) {
        return userModelParamsRepository.saveAndFlush(params);
    }

    /** 新事务回读，确保能看到并发请求已提交的行。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<UserModelParams> findByUserIdAndGameMode(Integer userId, String gameMode) {
        return userModelParamsRepository.findByUserIdAndGameMode(userId, gameMode);
    }
}
