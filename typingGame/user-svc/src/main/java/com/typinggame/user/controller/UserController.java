package com.typinggame.user.controller;

import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.dto.user.UserStatsDTO;
import com.typinggame.dto.user.UserUpdateDTO;
import com.typinggame.user.service.UserService;
import com.typinggame.user.support.UserViewMapper;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 用户公开档案 HTTP 入口：只返回 UserProfileDTO，不暴露 entity / 密码。
 */
@RestController
@RequestMapping("/api/v1/profiles")
public class UserController {

    @Autowired
    private UserService userService;

    /** 按 ID 查看档案（登录态由网关 / 安全过滤器保证）。 */
    @GetMapping("/{userId}")
    public ResponseEntity<ResultMessage<UserProfileDTO>> getUserById(@PathVariable("userId") Integer userId) {
        return ResponseEntity.ok(ResultMessage.success(UserViewMapper.toProfile(userService.getUserById(userId))));
    }

    /** 更新当前登录用户资料。 */
    @PatchMapping("/me")
    public ResponseEntity<ResultMessage<UserProfileDTO>> updateCurrentUser(@Valid @RequestBody UserUpdateDTO userUpdateDTO) {
        Integer userId = getCurrentUserId();
        return ResponseEntity.ok(ResultMessage.success(UserViewMapper.toProfile(userService.updateUser(userId, userUpdateDTO))));
    }

    /** 按 ID 更新资料（权限由服务层 / 网关策略约束）。 */
    @PatchMapping("/{userId}")
    public ResponseEntity<ResultMessage<UserProfileDTO>> updateUser(
            @PathVariable("userId") Integer userId,
            @Valid @RequestBody UserUpdateDTO userUpdateDTO) {
        return ResponseEntity.ok(ResultMessage.success(UserViewMapper.toProfile(userService.updateUser(userId, userUpdateDTO))));
    }

    private Integer getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !StringUtils.hasText(auth.getName())) {
            throw new RuntimeException("未登录或无法获取用户ID");
        }
        return Integer.parseInt(auth.getName());
    }

    /** 按用户名分页搜索档案列表。 */
    @GetMapping
    public ResponseEntity<ResultMessage<List<UserProfileDTO>>> searchUsers(
            @RequestParam(required = false) String username,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        List<UserProfileDTO> content = userService.getUsers(PageRequest.of(page, size), username)
                .map(UserViewMapper::toProfile)
                .getContent();
        return ResponseEntity.ok(ResultMessage.success(content));
    }

    /** 上传头像；仅允许操作本人。 */
    @PostMapping("/{userId}/avatar")
    public ResponseEntity<ResultMessage<String>> uploadAvatar(
            @PathVariable("userId") Integer userId,
            @RequestParam("file") MultipartFile file) {
        if (!getCurrentUserId().equals(userId)) {
            throw new AccessDeniedException("只能上传自己的头像");
        }
        String avatarUrl = userService.uploadAvatar(userId, file);
        return ResponseEntity.ok(ResultMessage.success(avatarUrl));
    }

    /** 用户对局统计摘要。 */
    @GetMapping("/{userId}/stats")
    public ResponseEntity<ResultMessage<UserStatsDTO>> getUserStats(@PathVariable("userId") Integer userId) {
        return ResponseEntity.ok(ResultMessage.success(userService.getUserGameStats(userId)));
    }
}
