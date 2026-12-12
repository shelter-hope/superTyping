package com.typinggame.auth.service.impl;

import com.typinggame.auth.dto.MfaRecoveryCodesDTO;
import com.typinggame.auth.dto.MfaSetupDTO;
import com.typinggame.auth.dto.MfaStatusDTO;
import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.MfaService;
import com.typinggame.auth.support.audit.UserAuditRecorder;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.auth.support.mfa.MfaSecretCipher;
import com.typinggame.auth.support.mfa.TotpService;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.OptionalLong;

/**
 * 双因素认证实现：TOTP 绑定/启用/停用与登录校验。
 *
 * <p>关键边界：
 * <ul>
 *   <li>密钥只以 AES-GCM 密文落库，恢复码只存 BCrypt 哈希且用后即删；</li>
 *   <li>TOTP 校验成功后记录时间步进，拒绝同一验证码在窗口内重复使用；</li>
 *   <li>被角色策略强制的账号不允许停用 MFA；策略判定依赖 user-svc 档案，查询失败时放行停用，
 *       登录时的强制声明仍会再次拦截，不会形成绕过。</li>
 * </ul>
 */
@Service
public class MfaServiceImpl implements MfaService {

    private static final Logger log = LoggerFactory.getLogger(MfaServiceImpl.class);

    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RECOVERY_CODE_LENGTH = 8;
    private static final int RECOVERY_CODE_HALF = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthCredentialRepository credentialRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final MfaSecretCipher secretCipher;
    private final MfaPolicy mfaPolicy;
    private final UserProfileClient userProfileClient;
    private final UserAuditRecorder userAuditRecorder;

    public MfaServiceImpl(AuthCredentialRepository credentialRepository,
                          BCryptPasswordEncoder passwordEncoder,
                          TotpService totpService,
                          MfaSecretCipher secretCipher,
                          MfaPolicy mfaPolicy,
                          UserProfileClient userProfileClient,
                          UserAuditRecorder userAuditRecorder) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
        this.totpService = totpService;
        this.secretCipher = secretCipher;
        this.mfaPolicy = mfaPolicy;
        this.userProfileClient = userProfileClient;
        this.userAuditRecorder = userAuditRecorder;
    }

    @Override
    @Transactional(readOnly = true)
    public MfaStatusDTO status(Integer userId) {
        AuthCredential credential = findCredential(userId);
        UserProfileDTO profile = profileOrNull(userId);
        boolean required = profile != null && mfaPolicy.isRequired(profile.getRole());
        return new MfaStatusDTO(credential.isMfaEnabled(), required, countRecoveryCodes(credential));
    }

    @Override
    @Transactional
    public MfaSetupDTO beginSetup(Integer userId) {
        AuthCredential credential = findCredential(userId);
        if (credential.isMfaEnabled()) {
            throw new BusinessException(409, "双因素认证已启用，请先停用后再重新绑定");
        }
        String secret = totpService.generateSecret();
        // 未启用的密钥先写入凭证行，确认验证码后才置 enabled，避免生成即生效
        credential.setMfaSecret(secretCipher.encrypt(secret));
        credential.setMfaEnabled(false);
        credential.setMfaEnabledAt(null);
        credential.setMfaLastUsedStep(null);
        credential.setMfaRecoveryCodes(null);
        credential.setUpdateTime(new Date());
        credentialRepository.save(credential);

        UserProfileDTO profile = profileOrNull(userId);
        String account = profile != null && profile.getUsername() != null
                ? profile.getUsername() : "user-" + userId;
        return new MfaSetupDTO(secret, totpService.otpauthUri(mfaPolicy.issuer(), account, secret));
    }

    @Override
    @Transactional
    public MfaRecoveryCodesDTO enable(Integer userId, String code) {
        AuthCredential credential = findCredential(userId);
        if (credential.isMfaEnabled()) {
            throw new BusinessException(409, "双因素认证已启用");
        }
        if (credential.getMfaSecret() == null || credential.getMfaSecret().isBlank()) {
            throw BusinessException.badRequest("请先生成双因素密钥");
        }
        String secret = secretCipher.decrypt(credential.getMfaSecret());
        if (secret == null) {
            throw BusinessException.internalError("双因素密钥不可用，请重新生成");
        }
        OptionalLong matchedStep = totpService.matchingStep(secret, code, Instant.now().getEpochSecond());
        if (matchedStep.isEmpty()) {
            throw BusinessException.badRequest("验证码错误或已过期");
        }

        List<String> plainCodes = generateRecoveryCodes(mfaPolicy.recoveryCodeCount());
        credential.setMfaEnabled(true);
        credential.setMfaEnabledAt(new Date());
        credential.setMfaLastUsedStep(matchedStep.getAsLong());
        credential.setMfaRecoveryCodes(joinHashes(plainCodes));
        credential.setUpdateTime(new Date());
        credentialRepository.save(credential);

        userAuditRecorder.record(new UserAuditEventDTO(
                userId, UserAuditAction.MFA_ENABLE, "启用双因素认证", true));
        log.info("用户启用双因素认证：userId={}", userId);
        return new MfaRecoveryCodesDTO(plainCodes);
    }

    @Override
    @Transactional
    public void disable(Integer userId, String password, String code) {
        AuthCredential credential = findCredential(userId);
        if (!credential.isMfaEnabled()) {
            throw BusinessException.badRequest("双因素认证未启用");
        }
        if (password == null || !passwordEncoder.matches(password, credential.getPasswordHash())) {
            throw BusinessException.badRequest("密码错误");
        }
        UserProfileDTO profile = profileOrNull(userId);
        if (profile != null && mfaPolicy.isRequired(profile.getRole())) {
            throw new BusinessException(409, "当前角色要求启用双因素认证，不能停用");
        }
        if (!verifyForLogin(credential, code)) {
            throw BusinessException.badRequest("验证码或恢复码错误");
        }

        credential.setMfaEnabled(false);
        credential.setMfaSecret(null);
        credential.setMfaRecoveryCodes(null);
        credential.setMfaEnabledAt(null);
        credential.setMfaLastUsedStep(null);
        credential.setUpdateTime(new Date());
        credentialRepository.save(credential);

        userAuditRecorder.record(new UserAuditEventDTO(
                userId, UserAuditAction.MFA_DISABLE, "停用双因素认证", true));
        log.info("用户停用双因素认证：userId={}", userId);
    }

    @Override
    @Transactional
    public boolean verifyForLogin(AuthCredential credential, String code) {
        if (credential == null || !credential.isMfaEnabled()) {
            return false;
        }
        String normalized = code == null ? "" : code.trim();
        if (normalized.matches("\\d{6}")) {
            return verifyTotp(credential, normalized);
        }
        return verifyRecoveryCode(credential, normalized);
    }

    private boolean verifyTotp(AuthCredential credential, String code) {
        String secret = secretCipher.decrypt(credential.getMfaSecret());
        if (secret == null) {
            return false;
        }
        OptionalLong matchedStep = totpService.matchingStep(secret, code, Instant.now().getEpochSecond());
        if (matchedStep.isEmpty()) {
            return false;
        }
        // 同一时间步（含 ±1 窗口内更早的步进）只允许成功一次，防止验证码被截获后重放
        Long lastUsedStep = credential.getMfaLastUsedStep();
        if (lastUsedStep != null && matchedStep.getAsLong() <= lastUsedStep) {
            return false;
        }
        credential.setMfaLastUsedStep(matchedStep.getAsLong());
        credential.setUpdateTime(new Date());
        credentialRepository.save(credential);
        return true;
    }

    private boolean verifyRecoveryCode(AuthCredential credential, String code) {
        String normalized = code.toUpperCase().replaceAll("[^A-Z0-9]", "");
        if (normalized.length() < RECOVERY_CODE_LENGTH) {
            return false;
        }
        List<String> hashes = splitRecoveryCodes(credential.getMfaRecoveryCodes());
        for (int index = 0; index < hashes.size(); index++) {
            if (passwordEncoder.matches(normalized, hashes.get(index))) {
                // 恢复码一次性：命中后立刻移除该哈希并落库
                hashes.remove(index);
                credential.setMfaRecoveryCodes(String.join("\n", hashes));
                credential.setUpdateTime(new Date());
                credentialRepository.save(credential);
                return true;
            }
        }
        return false;
    }

    private List<String> generateRecoveryCodes(int count) {
        List<String> codes = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            StringBuilder builder = new StringBuilder(RECOVERY_CODE_LENGTH + 1);
            for (int position = 0; position < RECOVERY_CODE_LENGTH; position++) {
                builder.append(RECOVERY_ALPHABET.charAt(RANDOM.nextInt(RECOVERY_ALPHABET.length())));
                if (position + 1 == RECOVERY_CODE_HALF) {
                    builder.append('-');
                }
            }
            codes.add(builder.toString());
        }
        return codes;
    }

    private String joinHashes(List<String> plainCodes) {
        List<String> hashes = new ArrayList<>(plainCodes.size());
        for (String plainCode : plainCodes) {
            hashes.add(passwordEncoder.encode(plainCode.toUpperCase().replaceAll("[^A-Z0-9]", "")));
        }
        return String.join("\n", hashes);
    }

    private List<String> splitRecoveryCodes(String value) {
        List<String> hashes = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return hashes;
        }
        for (String item : value.split("\n")) {
            if (!item.isBlank()) {
                hashes.add(item.trim());
            }
        }
        return hashes;
    }

    private int countRecoveryCodes(AuthCredential credential) {
        return splitRecoveryCodes(credential.getMfaRecoveryCodes()).size();
    }

    private AuthCredential findCredential(Integer userId) {
        return credentialRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.notFound("认证凭证不存在"));
    }

    /** 档案查询只用于角色策略与绑定账号名；旁路失败降级为不强制，不阻断 MFA 操作本身。 */
    private UserProfileDTO profileOrNull(Integer userId) {
        try {
            return userProfileClient.getById(userId);
        } catch (RuntimeException exception) {
            log.warn("读取用户档案失败，MFA 策略降级：userId={}, error={}", userId, exception.getMessage());
            return null;
        }
    }
}
