package com.typinggame.auth.controller;

import com.typinggame.auth.dto.MfaCodeRequest;
import com.typinggame.auth.dto.MfaDisableRequest;
import com.typinggame.auth.dto.MfaLoginRequest;
import com.typinggame.auth.dto.MfaRecoveryCodesDTO;
import com.typinggame.auth.dto.MfaSetupDTO;
import com.typinggame.auth.dto.MfaStatusDTO;
import com.typinggame.auth.service.AccountDeletionService;
import com.typinggame.auth.service.LoginService;
import com.typinggame.auth.service.MfaService;
import com.typinggame.auth.service.RegisterService;
import com.typinggame.auth.service.TokenService;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.auth.ChangePasswordDTO;
import com.typinggame.dto.auth.DeleteAccountDTO;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.auth.UserRegisterDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * 认证公开 API（与 user-svc 旧 AuthController 路径/请求/响应逐项对齐，Phase 2.2 切流承载方）：
 * 登录/注册/刷新为匿名入口（SecurityConfig 放行）；me/logout/change-password 需 Bearer token。
 * 兼容期内 user-svc 同路径端点仍存活（Phase 2.3 删除），网关只路由到本服务。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final LoginService loginService;
    private final RegisterService registerService;
    private final TokenService tokenService;
    private final AccountDeletionService accountDeletionService;
    private final MfaService mfaService;

    public AuthController(LoginService loginService, RegisterService registerService, TokenService tokenService,
                          AccountDeletionService accountDeletionService, MfaService mfaService) {
        this.loginService = loginService;
        this.registerService = registerService;
        this.tokenService = tokenService;
        this.accountDeletionService = accountDeletionService;
        this.mfaService = mfaService;
    }

    /** 注册：跨服务建用户 + 本服务建凭证，成功即登录态（返回双 token + 用户资料）。 */
    @PostMapping("/signup")
    public ResponseEntity<ResultMessage<TokenResponseDTO>> register(@Valid @RequestBody UserRegisterDTO userRegisterDTO) {
        TokenResponseDTO tokenResponseDTO = registerService.register(userRegisterDTO);
        return ResponseEntity.ok(ResultMessage.success(tokenResponseDTO));
    }

    /** 登录：账密校验（凭证归本服务），签发双 token；禁用账号 403。 */
    @PostMapping("/login")
    public ResponseEntity<ResultMessage<TokenResponseDTO>> login(@Valid @RequestBody UserLoginDTO userLoginDTO) {
        TokenResponseDTO tokenResponseDTO = loginService.login(userLoginDTO);
        return ResponseEntity.ok(ResultMessage.success(tokenResponseDTO));
    }

    /** 刷新令牌：query 参数传 refreshToken（与旧契约一致），换发全新双 token。 */
    @PostMapping("/refresh")
    public ResponseEntity<ResultMessage<TokenResponseDTO>> refreshToken(@RequestParam("refreshToken") String refreshToken) {
        TokenResponseDTO tokenResponseDTO = tokenService.refreshToken(refreshToken);
        return ResponseEntity.ok(ResultMessage.success(tokenResponseDTO));
    }

    /** 当前登录用户资料（userId 取自 JWT 过滤器写入的认证上下文，不信任前端入参）。 */
    @GetMapping("/me")
    public ResponseEntity<ResultMessage<UserDTO>> me() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Integer userId = parseUserId(authentication);
        UserDTO userDTO = loginService.me(userId);
        return ResponseEntity.ok(ResultMessage.success(userDTO));
    }

    /** 登出：吊销 access/refresh 双 token（幂等，无效 token 静默忽略）。 */
    @PostMapping("/logout")
    public ResponseEntity<ResultMessage<Void>> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(value = "refreshToken", required = false) String refreshToken) {
        String accessToken = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7) : null;
        tokenService.logout(accessToken, refreshToken);
        return ResponseEntity.ok(ResultMessage.success());
    }

    /** 修改密码：校验旧密码 + 新密确认，仅更新本服务凭证表。 */
    @PostMapping("/change-password")
    public ResponseEntity<ResultMessage<Boolean>> changePassword(@Valid @RequestBody ChangePasswordDTO changePasswordDTO) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Integer userId = parseUserId(authentication);
        boolean result = registerService.changePassword(userId, changePasswordDTO);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    /**
     * 注销账号：必须重新输入密码与用户名确认。
     * 成功即删除本服务凭证并吊销该用户全部令牌；任一服务清理失败返回 503，账号保留可重试。
     */
    @DeleteMapping("/account")
    public ResponseEntity<ResultMessage<Void>> deleteAccount(@Valid @RequestBody DeleteAccountDTO deleteAccountDTO) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Integer userId = parseUserId(authentication);
        accountDeletionService.deleteAccount(userId, deleteAccountDTO);
        return ResponseEntity.ok(ResultMessage.success());
    }

    /** 登录第二步：校验挑战令牌 + TOTP/恢复码，成功换发正式双 token（匿名入口，由挑战令牌鉴权）。 */
    @PostMapping("/mfa/login")
    public ResponseEntity<ResultMessage<TokenResponseDTO>> completeMfaLogin(@Valid @RequestBody MfaLoginRequest request) {
        return ResponseEntity.ok(ResultMessage.success(loginService.completeMfaLogin(request)));
    }

    /** 当前账号 MFA 状态：是否已启用、角色是否被要求启用、剩余恢复码数量。 */
    @GetMapping("/mfa/status")
    public ResponseEntity<ResultMessage<MfaStatusDTO>> mfaStatus() {
        Integer userId = parseUserId(SecurityContextHolder.getContext().getAuthentication());
        return ResponseEntity.ok(ResultMessage.success(mfaService.status(userId)));
    }

    /**
     * 生成 TOTP 密钥（未启用状态）：密钥仅本次返回，重复调用会覆盖上一次未确认的密钥。
     * 已启用时必须先停用，避免无二次确认直接换绑。
     */
    @PostMapping("/mfa/setup")
    public ResponseEntity<ResultMessage<MfaSetupDTO>> setupMfa() {
        Integer userId = parseUserId(SecurityContextHolder.getContext().getAuthentication());
        return ResponseEntity.ok(ResultMessage.success(mfaService.beginSetup(userId)));
    }

    /** 确认绑定：校验认证器验证码后启用，返回仅展示一次的恢复码。 */
    @PostMapping("/mfa/enable")
    public ResponseEntity<ResultMessage<MfaRecoveryCodesDTO>> enableMfa(@Valid @RequestBody MfaCodeRequest request) {
        Integer userId = parseUserId(SecurityContextHolder.getContext().getAuthentication());
        return ResponseEntity.ok(ResultMessage.success(mfaService.enable(userId, request.getCode())));
    }

    /** 停用双因素认证：需密码 + 验证码/恢复码；被角色策略强制时返回 409。 */
    @PostMapping("/mfa/disable")
    public ResponseEntity<ResultMessage<Void>> disableMfa(@Valid @RequestBody MfaDisableRequest request) {
        Integer userId = parseUserId(SecurityContextHolder.getContext().getAuthentication());
        mfaService.disable(userId, request.getPassword(), request.getCode());
        return ResponseEntity.ok(ResultMessage.success());
    }

    /** 认证上下文 → userId：匿名请求无 Authentication，此处直接 401 语义。 */
    private Integer parseUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw BusinessException.unauthorized("未登录");
        }
        return Integer.parseInt(authentication.getName());
    }
}
