package com.typinggame.user.controller;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.dto.user.UserProfilesQueryDTO;
import com.typinggame.user.dto.InternalUserCreateDTO;
import com.typinggame.user.service.InternalUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;

/**
 * 集群内用户数据接口：用户原型的唯一查询/回写入口。
 * 网关屏蔽 /internal/，仅集群内可达。
 * 建用户/删用户/按用户名查/刷登录时间为 auth-svc 认证迁移（Phase 2.2）新增链路。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/users")
public class InternalUserController {

    private final InternalUserService internalUserService;

    public InternalUserController(InternalUserService internalUserService) {
        this.internalUserService = internalUserService;
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserProfileDTO> profile(@PathVariable("userId") Integer userId) {
        UserProfileDTO profile = internalUserService.getProfile(userId);
        return profile == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(profile);
    }

    /** auth-svc 登录/刷新流程按用户名解析用户（userId/role/status）；不存在返回 404。 */
    @GetMapping("/username/{username}")
    public ResponseEntity<UserProfileDTO> byUsername(@PathVariable("username") String username) {
        UserProfileDTO profile = internalUserService.getByUsername(username);
        return profile == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(profile);
    }

    /** auth-svc 注册流程建用户主数据（不写密码列）；重名抛 409。 */
    @PostMapping
    public ResponseEntity<UserProfileDTO> create(@Valid @RequestBody InternalUserCreateDTO create) {
        return ResponseEntity.ok(internalUserService.createUser(create));
    }

    /** auth-svc 注册补偿删除（凭证写入失败回滚）；用户不存在返回 deleted=false。 */
    @DeleteMapping("/{userId}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable("userId") Integer userId) {
        return ResponseEntity.ok(Map.of("deleted", internalUserService.deleteUser(userId)));
    }

    /** auth-svc 登录成功后刷新 last_login_time；用户不存在静默返回（尽力调用语义）。 */
    @PostMapping("/{userId}/last-login")
    public ResponseEntity<Map<String, Object>> touchLastLogin(@PathVariable("userId") Integer userId) {
        internalUserService.touchLastLogin(userId);
        return ResponseEntity.ok(Map.of("updated", true));
    }

    @PostMapping("/batch")
    public ResponseEntity<List<UserProfileDTO>> profiles(@RequestBody(required = false) UserProfilesQueryDTO query) {
        return ResponseEntity.ok(internalUserService.getProfiles(query == null ? List.of() : query.getUserIds()));
    }

    @GetMapping("/ids")
    public ResponseEntity<List<Integer>> ids() {
        return ResponseEntity.ok(internalUserService.getAllUserIds());
    }

    @GetMapping("/{userId}/exists")
    public ResponseEntity<Map<String, Object>> exists(@PathVariable("userId") Integer userId) {
        return ResponseEntity.ok(Map.of("exists", internalUserService.exists(userId)));
    }

    @PostMapping("/{userId}/game-summary")
    public ResponseEntity<UserProfileDTO> applyGameSummary(@PathVariable("userId") Integer userId,
                                                           @RequestBody UserGameSummaryDTO summary) {
        UserProfileDTO profile = internalUserService.applyGameSummary(userId, summary);
        return profile == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(profile);
    }

    @PostMapping("/{userId}/daily-stats")
    public ResponseEntity<Map<String, Object>> upsertDailyStats(@PathVariable("userId") Integer userId,
                                                                @RequestBody DailyStatsUpdateDTO update) {
        internalUserService.upsertDailyStats(userId, update);
        return ResponseEntity.ok(Map.of("updated", true));
    }
}
