package com.typinggame.user.service.impl;

import com.typinggame.common.file.FilePolicy;
import com.typinggame.dto.user.UserStatsDTO;
import com.typinggame.dto.user.UserUpdateDTO;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.repository.UserInfoRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.service.UserService;
import com.typinggame.user.support.storage.AvatarFileStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private UserInfoRepository userInfoRepository;

    @Autowired
    private UserDailyStatsRepository userDailyStatsRepository;

    @Autowired
    private AvatarFileStore avatarFileStore;

    @Override
    public UserInfo getUserById(Integer userId) {
        Optional<UserInfo> userOptional = userInfoRepository.findByUserId(userId);
        return userOptional.orElse(null);
    }

    @Override
    public Page<UserInfo> getUsers(Pageable pageable, String searchTerm) {
        if (searchTerm != null && !searchTerm.trim().isEmpty()) {
            return userInfoRepository.findByUsernameContainingOrNicknameContaining(searchTerm, searchTerm, pageable);
        }
        return userInfoRepository.findAll(pageable);
    }

    @Override
    public UserInfo updateUser(Integer userId, UserUpdateDTO userUpdateDTO) {
        Optional<UserInfo> userOptional = userInfoRepository.findById(userId);
        if (userOptional.isPresent()) {
            UserInfo userInfo = userOptional.get();

            if (userUpdateDTO.getNickname() != null) {
                userInfo.setNickname(userUpdateDTO.getNickname());
            }
            if (userUpdateDTO.getAvatar() != null) {
                userInfo.setAvatar(userUpdateDTO.getAvatar());
            }
            if (userUpdateDTO.getSignature() != null) {
                userInfo.setSignature(userUpdateDTO.getSignature());
            }
            if (userUpdateDTO.getUsername() != null && !userUpdateDTO.getUsername().isEmpty()) {
                userInfo.setUsername(userUpdateDTO.getUsername());
            }

            return userInfoRepository.save(userInfo);
        }
        return null;
    }

    @Override
    public String uploadAvatar(Integer userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("头像文件不能为空");
        }
        // 头像仅按 Content-Type 校验，落盘扩展名由统一 MIME 表反查，避免与服务内白名单漂移
        String extension = FilePolicy.avatarExtensionFor(file.getContentType());
        if (extension == null) {
            throw new IllegalArgumentException("仅支持 jpg、png、webp、gif 头像文件");
        }
        FilePolicy.requireSize(file.getSize(), FilePolicy.AVATAR_MAX_BYTES, "头像文件不能超过2MB");

        UserInfo userInfo = userInfoRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        String fileName = avatarFileStore.save(file, extension);
        String avatarUrl = AvatarFileStore.URL_PREFIX + fileName;
        userInfo.setAvatar(avatarUrl);
        userInfo.setUpdateTime(new Date());
        userInfoRepository.save(userInfo);
        return avatarUrl;
    }

    @Override
    public UserStatsDTO getUserGameStats(Integer userId) {
        UserInfo user = getUserById(userId);
        UserStatsDTO statsDTO = new UserStatsDTO();
        if (user != null) {
            statsDTO.setUserId(user.getUserId());
            statsDTO.setUsername(user.getUsername());
            statsDTO.setTotalGames(user.getGameNum() != null ? user.getGameNum() : 0);
            statsDTO.setBestScore(user.getBestScore() != null ? user.getBestScore() : 0);
            statsDTO.setAverageAccuracy(user.getAvgAccuracy() != null ? user.getAvgAccuracy().doubleValue() : 0.0);
        }
        return statsDTO;
    }

    @Override
    public boolean updateUserRole(Integer userId, String role) {
        Optional<UserInfo> userOptional = userInfoRepository.findById(userId);
        if (userOptional.isPresent()) {
            UserInfo userInfo = userOptional.get();
            userInfo.setRole(role);
            userInfoRepository.save(userInfo);
            return true;
        }
        return false;
    }

    @Override
    public void deleteUserGameData(Integer userId) {
        userDailyStatsRepository.deleteByUserId(userId);
    }

    @Override
    public List<UserDailyStats> getDailyStats(Integer userId, java.time.LocalDate date, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        if (date != null) {
            // 单日查询最多一行；查不到时必须返回空列表，List.of(null) 会抛 NPE 破坏「空列表返回 []」契约
            return userDailyStatsRepository.findByUserIdAndStatDate(userId, date)
                    .map(List::of)
                    .orElseGet(List::of);
        } else if (startDate != null && endDate != null) {
            return userDailyStatsRepository.findByUserIdAndStatDateBetween(userId, startDate, endDate);
        } else if (startDate != null) {
            return userDailyStatsRepository.findByUserIdAndStatDateAfter(userId, startDate);
        } else if (endDate != null) {
            return userDailyStatsRepository.findByUserIdAndStatDateBefore(userId, endDate);
        } else {
            return userDailyStatsRepository.findByUserId(userId);
        }
    }

    @Override
    public Object getDailyStatsSummary(Integer userId, String period) {
        java.time.LocalDate endDate = java.time.LocalDate.now();
        java.time.LocalDate startDate;

        switch (period.toLowerCase()) {
            case "week":
                startDate = endDate.minusWeeks(1);
                break;
            case "month":
                startDate = endDate.minusMonths(1);
                break;
            case "year":
                startDate = endDate.minusYears(1);
                break;
            default:
                startDate = endDate.minusWeeks(1);
        }

        List<UserDailyStats> stats = userDailyStatsRepository.findByUserIdAndStatDateBetween(userId, startDate, endDate);

        Map<String, Object> summary = new java.util.HashMap<>();
        int totalGames = 0;
        int totalScore = 0;
        double speedSum = 0;
        double accuracySum = 0;

        for (UserDailyStats stat : stats) {
            if (stat != null) {
                int dayGames = stat.getGameCount() != null ? stat.getGameCount() : 0;
                totalGames += dayGames;
                totalScore += stat.getTotalScore() != null ? stat.getTotalScore() : 0;
                // 日表存的是当日场次加权均值，周期汇总必须再按场次加权，否则会退化成「日均值的均值守」
                speedSum += (stat.getAvgSpeed() != null ? stat.getAvgSpeed().doubleValue() : 0) * dayGames;
                accuracySum += (stat.getAvgAccuracy() != null ? stat.getAvgAccuracy().doubleValue() : 0) * dayGames;
            }
        }

        summary.put("totalGames", totalGames);
        summary.put("totalScore", totalScore);
        summary.put("averageSpeed", totalGames > 0 ? speedSum / totalGames : 0);
        summary.put("averageAccuracy", totalGames > 0 ? accuracySum / totalGames : 0);
        summary.put("period", period);
        summary.put("startDate", startDate);
        summary.put("endDate", endDate);

        return summary;
    }
}
