package com.typinggame.auth.controller;

import com.typinggame.auth.dto.ApiKeyCreateRequest;
import com.typinggame.auth.dto.ApiKeyCreatedView;
import com.typinggame.auth.dto.ApiKeyUsagePoint;
import com.typinggame.auth.dto.ApiKeyView;
import com.typinggame.auth.service.ApiKeyService;
import com.typinggame.common.admin.AdminPageSupport;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 管理端 API Key 内部接口（`/api/v1/internal/admin/api-keys`），由 admin-svc 代理转发。
 *
 * <p>权限由 admin-svc 的 AdminDomainPolicy 校验（平台域；写操作仅超级管理员），
 * 本服务只做签名/吊销与出站视图，不重复判定管理员角色。
 */
@RestController
@RequestMapping("/api/v1/internal/admin/api-keys")
public class InternalAdminApiKeyController {

    private final ApiKeyService apiKeyService;

    public InternalAdminApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @GetMapping
    public ResponseEntity<ResultMessage<Map<String, Object>>> list(
            @RequestParam Integer userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        Page<ApiKeyView> result = apiKeyService.list(userId, page, pageSize);
        return ResponseEntity.ok(ResultMessage.success(AdminPageSupport.pageMap("items", result, view -> view)));
    }

    /** 创建：响应含一次性明文 plainKey，调用方必须立即保存，刷新/重查无法找回。 */
    @PostMapping
    public ResponseEntity<ResultMessage<ApiKeyCreatedView>> create(@Valid @RequestBody ApiKeyCreateRequest request) {
        return ResponseEntity.ok(ResultMessage.success(apiKeyService.create(request)));
    }

    /** 吊销（幂等）：仅置状态为 0，不物理删除，保留审计线索。 */
    @DeleteMapping("/{id}")
    public ResponseEntity<ResultMessage<Boolean>> revoke(@PathVariable Long id) {
        apiKeyService.revoke(id);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    /** 调用量明细：按自然日返回最近 N 天（默认 7、最大 30），用于运营核对第三方用量。 */
    @GetMapping("/{id}/usage")
    public ResponseEntity<ResultMessage<List<ApiKeyUsagePoint>>> usage(
            @PathVariable Long id,
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(ResultMessage.success(apiKeyService.usage(id, days)));
    }
}
