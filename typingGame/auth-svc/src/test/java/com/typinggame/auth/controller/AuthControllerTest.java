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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证 API 契约：登录/注册/刷新透传、需登录端点从认证上下文取 userId、
 * 未登录 401、登出令牌解析、MFA 全套端点委派。
 */
class AuthControllerTest {

    private LoginService loginService;
    private RegisterService registerService;
    private TokenService tokenService;
    private AccountDeletionService accountDeletionService;
    private MfaService mfaService;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        loginService = mock(LoginService.class);
        registerService = mock(RegisterService.class);
        tokenService = mock(TokenService.class);
        accountDeletionService = mock(AccountDeletionService.class);
        mfaService = mock(MfaService.class);
        controller = new AuthController(loginService, registerService, tokenService,
                accountDeletionService, mfaService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(int userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of()));
    }

    @Test
    void anonymousEndpointsDelegate() {
        UserLoginDTO login = new UserLoginDTO();
        UserRegisterDTO register = new UserRegisterDTO();
        TokenResponseDTO loginTokens = new TokenResponseDTO();
        TokenResponseDTO registerTokens = new TokenResponseDTO();
        TokenResponseDTO refreshed = new TokenResponseDTO();
        when(loginService.login(login)).thenReturn(loginTokens);
        when(registerService.register(register)).thenReturn(registerTokens);
        when(tokenService.refreshToken("r-1")).thenReturn(refreshed);

        assertSame(loginTokens, controller.login(login).getBody().getData());
        assertSame(registerTokens, controller.register(register).getBody().getData());
        assertSame(refreshed, controller.refreshToken("r-1").getBody().getData());
    }

    @Test
    void meUsesAuthenticatedUser() {
        loginAs(7);
        UserDTO user = new UserDTO();
        when(loginService.me(7)).thenReturn(user);

        assertSame(user, controller.me().getBody().getData());
    }

    @Test
    void authenticatedEndpointsRejectAnonymous() {
        assertEquals(401, assertThrows(BusinessException.class, () -> controller.me()).getCode());
        assertEquals(401, assertThrows(BusinessException.class,
                () -> controller.changePassword(new ChangePasswordDTO())).getCode());
        assertEquals(401, assertThrows(BusinessException.class,
                () -> controller.deleteAccount(new DeleteAccountDTO())).getCode());
        assertEquals(401, assertThrows(BusinessException.class, () -> controller.mfaStatus()).getCode());
        assertEquals(401, assertThrows(BusinessException.class, () -> controller.setupMfa()).getCode());
        assertEquals(401, assertThrows(BusinessException.class,
                () -> controller.enableMfa(new MfaCodeRequest())).getCode());
        assertEquals(401, assertThrows(BusinessException.class,
                () -> controller.disableMfa(new MfaDisableRequest())).getCode());
    }

    @Test
    void logoutParsesBearerAndRefreshToken() {
        controller.logout("Bearer access-1", "refresh-1");
        verify(tokenService).logout("access-1", "refresh-1");

        controller.logout(null, null);
        verify(tokenService).logout(isNull(), isNull());
    }

    @Test
    void changePasswordAndDeleteAccountUseAuthenticatedUser() {
        loginAs(7);
        ChangePasswordDTO change = new ChangePasswordDTO();
        DeleteAccountDTO delete = new DeleteAccountDTO();
        when(registerService.changePassword(7, change)).thenReturn(true);

        assertTrue(controller.changePassword(change).getBody().getData());
        controller.deleteAccount(delete);
        verify(accountDeletionService).deleteAccount(7, delete);
    }

    @Test
    void mfaEndpointsDelegate() {
        loginAs(7);
        MfaStatusDTO status = new MfaStatusDTO();
        MfaSetupDTO setup = new MfaSetupDTO();
        MfaRecoveryCodesDTO recovery = new MfaRecoveryCodesDTO();
        TokenResponseDTO tokens = new TokenResponseDTO();
        MfaLoginRequest mfaLogin = new MfaLoginRequest();
        MfaCodeRequest enable = new MfaCodeRequest();
        enable.setCode("123456");
        MfaDisableRequest disable = new MfaDisableRequest();
        disable.setPassword("secret");
        disable.setCode("123456");
        when(mfaService.status(7)).thenReturn(status);
        when(mfaService.beginSetup(7)).thenReturn(setup);
        when(mfaService.enable(7, "123456")).thenReturn(recovery);
        when(loginService.completeMfaLogin(mfaLogin)).thenReturn(tokens);

        assertSame(status, controller.mfaStatus().getBody().getData());
        assertSame(setup, controller.setupMfa().getBody().getData());
        assertSame(recovery, controller.enableMfa(enable).getBody().getData());
        controller.disableMfa(disable);
        verify(mfaService).disable(7, "secret", "123456");
        assertSame(tokens, controller.completeMfaLogin(mfaLogin).getBody().getData());
        verify(loginService).completeMfaLogin(any());
    }
}
