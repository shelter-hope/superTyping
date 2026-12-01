package com.typinggame.user.service;

import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.user.dto.InternalUserCreateDTO;

import java.util.List;

/**
 * 集群内用户数据访问：其它服务通过 HTTP 读取用户档案、回写对局汇总，
 * 不再直连 user_info 表（用户数据唯一归属 user-svc）。
 */
public interface InternalUserService {

    /** 用户档案；不存在返回 null。 */
    UserProfileDTO getProfile(Integer userId);

    /** 批量用户档案，保持入参顺序并跳过不存在的用户。 */
    List<UserProfileDTO> getProfiles(List<Integer> userIds);

    /** 全部用户 ID（聊天广播等场景）。 */
    List<Integer> getAllUserIds();

    boolean exists(Integer userId);

    /** 一局结束后的汇总回写：最佳成绩判定与总场数累加在 user-svc 内部完成。 */
    UserProfileDTO applyGameSummary(Integer userId, UserGameSummaryDTO summary);

    /** 按日期累加一局的对局统计；统计口径（加权均值、峰值、场次累加）在 user-svc 内部完成。 */
    void upsertDailyStats(Integer userId, com.typinggame.dto.user.DailyStatsUpdateDTO update);

    /** 认证迁 auth-svc 后的注册建用户入口：只写资料不写密码，同事务完成注册初始化；重名抛 409。 */
    UserProfileDTO createUser(InternalUserCreateDTO create);

    /** 注册补偿删除：仅用于 auth-svc 凭证写入失败后的回滚，删除用户行与注册初始化数据；用户不存在返回 false。 */
    boolean deleteUser(Integer userId);

    /** 按用户名查档案（auth-svc 登录解析 username→userId/role/status）；不存在返回 null。 */
    UserProfileDTO getByUsername(String username);

    /** 登录成功后刷新 user_info.last_login_time（auth-svc 尽力调用，失败不影响登录）。 */
    void touchLastLogin(Integer userId);
}
