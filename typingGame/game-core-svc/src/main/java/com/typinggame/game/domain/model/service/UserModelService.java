package com.typinggame.game.domain.model.service;

import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * 用户模型参数的跨域门面：record / game 域经此读写模型参数与自适应日志，
 * 不直接依赖 model 域仓储。方法随调用方事务运行，自身不引入新的事务边界。
 */
public interface UserModelService {

    /** 读取指定用户在某模式下的模型参数，不存在时返回空。 */
    Optional<UserModelParams> findUserModelParams(Integer userId, String gameMode);

    /**
     * 读取模型参数，不存在时用候选工厂生成并首次落库。
     * 并发首次结算由数据库唯一键兜底：插入冲突后回读先写入的行，不向调用方抛 500。
     */
    UserModelParams findOrCreateUserModelParams(Integer userId, String gameMode,
                                                Supplier<UserModelParams> candidateFactory);

    /** 落库模型参数，新增或更新由实体主键决定。 */
    UserModelParams saveUserModelParams(UserModelParams params);

    /** 读取模式的初始化参数；缺省时返回空实体，便于调用方套用默认值。 */
    ModelInitParams findInitParams(String gameMode);

    /** 写一条模型自适应日志。 */
    UserModelAdaptLog saveAdaptLog(UserModelAdaptLog log);

    /** 首次进入时按系统初始化参数补全该用户各模式的模型参数，已存在的模式跳过。 */
    void bootstrapUserModelParams(Integer userId);
}
