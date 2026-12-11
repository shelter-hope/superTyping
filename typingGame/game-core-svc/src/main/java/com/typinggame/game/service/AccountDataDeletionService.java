package com.typinggame.game.service;

/**
 * 账号注销数据清理：删除 game-core 拥有的对局、怪物、统计、模型与排行榜数据。
 * 仅由认证服务通过内部接口调用，幂等且可重复执行。
 */
public interface AccountDataDeletionService {

    /**
     * 清理指定用户在本服务的全部数据。
     *
     * @return 是否命中过该用户的任何数据；未命中返回 false（仍视为成功，便于重试）
     */
    boolean deleteUserData(Integer userId);
}
