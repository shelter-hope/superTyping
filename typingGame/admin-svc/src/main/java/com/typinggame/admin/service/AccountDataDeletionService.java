package com.typinggame.admin.service;

import com.typinggame.admin.repository.AdminOperationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号注销清理：审计日志不可硬删，按合规保留最小要素，仅把操作人身份匿名化。
 */
@Service
public class AccountDataDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDataDeletionService.class);

    private final AdminOperationLogRepository operationLogRepository;

    public AccountDataDeletionService(AdminOperationLogRepository operationLogRepository) {
        this.operationLogRepository = operationLogRepository;
    }

    /** 匿名化该用户的后台操作日志；返回被处理的行数，幂等。 */
    @Transactional
    public boolean deleteUserData(Integer userId) {
        if (userId == null) {
            return false;
        }
        int anonymized = operationLogRepository.anonymizeByOperatorId(userId);
        log.info("账号注销已匿名化 admin 操作日志, userId={}, 行数={}", userId, anonymized);
        return true;
    }
}
