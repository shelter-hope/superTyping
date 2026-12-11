package com.typinggame.user.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.user.dto.InternalUserCreateDTO;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.FriendRelationRepository;
import com.typinggame.user.repository.TrainingGoalRepository;
import com.typinggame.user.repository.UserAppConfigRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.repository.UserInfoRepository;
import com.typinggame.user.repository.UserInfoSnapshotRepository;
import com.typinggame.user.service.InternalUserService;
import com.typinggame.user.service.UserRegistrationInitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Service
public class InternalUserServiceImpl implements InternalUserService {

    private static final Logger log = LoggerFactory.getLogger(InternalUserServiceImpl.class);

    private final UserInfoRepository userInfoRepository;
    private final UserDailyStatsRepository userDailyStatsRepository;
    private final UserAppConfigRepository userAppConfigRepository;
    private final TrainingGoalRepository trainingGoalRepository;
    private final UserInfoSnapshotRepository userInfoSnapshotRepository;
    private final FriendRelationRepository friendRelationRepository;
    private final UserRegistrationInitService userRegistrationInitService;

    public InternalUserServiceImpl(UserInfoRepository userInfoRepository,
                                   UserDailyStatsRepository userDailyStatsRepository,
                                   UserAppConfigRepository userAppConfigRepository,
                                   TrainingGoalRepository trainingGoalRepository,
                                   UserInfoSnapshotRepository userInfoSnapshotRepository,
                                   FriendRelationRepository friendRelationRepository,
                                   UserRegistrationInitService userRegistrationInitService) {
        this.userInfoRepository = userInfoRepository;
        this.userDailyStatsRepository = userDailyStatsRepository;
        this.userAppConfigRepository = userAppConfigRepository;
        this.trainingGoalRepository = trainingGoalRepository;
        this.userInfoSnapshotRepository = userInfoSnapshotRepository;
        this.friendRelationRepository = friendRelationRepository;
        this.userRegistrationInitService = userRegistrationInitService;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDTO getProfile(Integer userId) {
        if (userId == null) {
            return null;
        }
        return userInfoRepository.findById(userId).map(InternalUserServiceImpl::toProfile).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserProfileDTO> getProfiles(List<Integer> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<Integer> distinct = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return List.of();
        }
        List<UserProfileDTO> result = new ArrayList<>(distinct.size());
        userInfoRepository.findAllById(distinct).forEach(user -> result.add(toProfile(user)));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Integer> getAllUserIds() {
        return userInfoRepository.findAllUserIds();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(Integer userId) {
        return userId != null && userInfoRepository.existsById(userId);
    }

    @Override
    @Transactional
    public UserProfileDTO applyGameSummary(Integer userId, UserGameSummaryDTO summary) {
        if (userId == null || summary == null) {
            return null;
        }
        UserInfo user = userInfoRepository.findById(userId).orElse(null);
        if (user == null) {
            return null;
        }
        int score = summary.getTotalScore() == null ? 0 : summary.getTotalScore();
        if (user.getBestScore() == null || score > user.getBestScore()) {
            user.setBestScore(score);
            user.setBestRound(summary.getRoundNum());
            user.setBestSpeed(summary.getPeakSpeed());
            user.setBestAccuracy(summary.getPeakAccuracy());
        }
        int oldCount = user.getGameNum() == null ? 0 : user.getGameNum();
        int newCount = oldCount + 1;
        user.setGameNum(newCount);
        // 累计平均：avg_* 表示历史全量按场次加权，而不是「最近一局」；旧值缺失时不把历史当 0 摊低均值
        user.setAvgSpeed(accumulateAverage(user.getAvgSpeed(), oldCount, summary.getAvgSpeed(), newCount));
        user.setAvgAccuracy(accumulateAverage(user.getAvgAccuracy(), oldCount, summary.getAvgAccuracy(), newCount));
        user.setPeakAccuracy(max(user.getPeakAccuracy(), summary.getPeakAccuracy()));
        user.setUpdateTime(new Date());
        return toProfile(userInfoRepository.save(user));
    }

    @Override
    @Transactional
    public void upsertDailyStats(Integer userId, DailyStatsUpdateDTO update) {
        if (userId == null || update == null) {
            return;
        }
        LocalDate statDate = update.getStatDate() == null ? LocalDate.now() : update.getStatDate();
        UserDailyStats stats = userDailyStatsRepository
                .findByUserIdAndStatDate(userId, statDate)
                .orElseGet(() -> {
                    UserDailyStats created = new UserDailyStats();
                    created.setUserId(userId);
                    created.setStatDate(statDate);
                    created.setGameCount(0);
                    created.setTotalScore(0);
                    created.setTotalChars(0);
                    created.setCorrectChars(0);
                    created.setAvgSpeed(BigDecimal.ZERO);
                    created.setAvgAccuracy(BigDecimal.ZERO);
                    created.setPeakSpeed(BigDecimal.ZERO);
                    created.setPeakAccuracy(BigDecimal.ZERO);
                    created.setCreateTime(new Date());
                    return created;
                });
        int oldCount = safeInt(stats.getGameCount());
        int newCount = oldCount + 1;
        stats.setGameCount(newCount);
        stats.setTotalScore(safeInt(stats.getTotalScore()) + safeInt(update.getTotalScore()));
        stats.setTotalChars(safeInt(stats.getTotalChars()) + safeInt(update.getTotalChars()));
        stats.setCorrectChars(safeInt(stats.getCorrectChars()) + safeInt(update.getCorrectChars()));
        stats.setAvgSpeed(weightedAverage(stats.getAvgSpeed(), oldCount, update.getAvgSpeed(), newCount));
        stats.setAvgAccuracy(weightedAverage(stats.getAvgAccuracy(), oldCount, update.getAvgAccuracy(), newCount));
        stats.setPeakSpeed(max(stats.getPeakSpeed(), update.getPeakSpeed()));
        stats.setPeakAccuracy(max(stats.getPeakAccuracy(), update.getPeakAccuracy()));
        if (update.getGameMode() != null) {
            stats.setGameMode(update.getGameMode());
        }
        stats.setUpdateTime(new Date());
        userDailyStatsRepository.save(stats);
    }

    private static int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    @Override
    @Transactional
    public UserProfileDTO createUser(InternalUserCreateDTO create) {
        // 预检 + 唯一约束兜底双重拦截：并发注册时靠 DataIntegrityViolation 报 409
        if (userInfoRepository.findByUsername(create.getUsername()).isPresent()) {
            throw new BusinessException(409, "用户名已存在");
        }
        UserInfo userInfo = new UserInfo();
        userInfo.setUsername(create.getUsername());
        // 密码列刻意不写：凭证哈希归 auth-svc 独占，此处只维护用户主数据
        userInfo.setNickname(create.getNickname());
        userInfo.setRole("user");
        userInfo.setStatus(UserInfo.STATUS_ACTIVE);
        userInfo.setEnabled(true);

        UserInfo savedUser;
        try {
            savedUser = userInfoRepository.save(userInfo);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(409, "用户名已存在");
        }

        // 注册初始化（应用偏好 + game-core bootstrap）与建用户同事务，保证新账号数据完整
        userRegistrationInitService.initForNewUser(savedUser);
        return toProfile(savedUser);
    }

    @Override
    @Transactional
    public boolean deleteUser(Integer userId) {
        if (userId == null) {
            return false;
        }
        UserInfo user = userInfoRepository.findById(userId).orElse(null);
        if (user == null) {
            return false;
        }
        // 删除该用户在 user-svc 拥有的全部数据：注册初始化产物、每日统计、训练目标、
        // 历史快照与好友关系。跨服务数据由注销编排方逐服务调用，此处保持本服务内同事务原子。
        userAppConfigRepository.deleteByUserId(userId);
        userDailyStatsRepository.deleteByUserId(userId);
        trainingGoalRepository.deleteByUserId(userId);
        userInfoSnapshotRepository.deleteByUserId(userId);
        friendRelationRepository.deleteByUserIdOrFriendUserId(userId, userId);
        userInfoRepository.delete(user);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDTO getByUsername(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return userInfoRepository.findByUsername(username).map(InternalUserServiceImpl::toProfile).orElse(null);
    }

    @Override
    @Transactional
    public void touchLastLogin(Integer userId) {
        if (userId == null) {
            return;
        }
        userInfoRepository.findById(userId).ifPresent(user -> {
            user.setLastLoginTime(new Date());
            userInfoRepository.save(user);
        });
    }

    /** 累计平均：无历史均值或无历史场次时直接采用新值，避免把缺失历史当成 0 摊低整体均值。 */
    private static BigDecimal accumulateAverage(BigDecimal oldValue, int oldCount, BigDecimal newValue, int newCount) {
        if (oldValue == null || oldCount <= 0) {
            return newValue;
        }
        return weightedAverage(oldValue, oldCount, newValue, newCount);
    }

    private static BigDecimal weightedAverage(BigDecimal oldValue, int oldCount, BigDecimal newValue, int newCount) {
        BigDecimal oldSum = (oldValue == null ? BigDecimal.ZERO : oldValue)
                .multiply(BigDecimal.valueOf(Math.max(0, oldCount)));
        BigDecimal incoming = newValue == null ? BigDecimal.ZERO : newValue;
        return oldSum.add(incoming)
                .divide(BigDecimal.valueOf(Math.max(1, newCount)), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal max(BigDecimal left, BigDecimal right) {
        BigDecimal l = left == null ? BigDecimal.ZERO : left;
        BigDecimal r = right == null ? BigDecimal.ZERO : right;
        return l.max(r);
    }

    private static UserProfileDTO toProfile(UserInfo user) {
        return UserProfileDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .signature(user.getSignature())
                .avatar(user.getAvatar())
                .role(user.getRole())
                .status(user.getStatus())
                .enabled(user.getEnabled())
                .bestScore(user.getBestScore())
                .bestRound(user.getBestRound())
                .bestSpeed(user.getBestSpeed())
                .bestAccuracy(user.getBestAccuracy())
                .avgSpeed(user.getAvgSpeed())
                .avgAccuracy(user.getAvgAccuracy())
                .peakAccuracy(user.getPeakAccuracy())
                .gameNum(user.getGameNum())
                .build();
    }
}
