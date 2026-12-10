package com.typinggame.game.domain.model.controller;

import com.typinggame.game.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 模型域的 internal admin 端点：模型常量/初始化参数/自适应日志/用户模型参数。
 * 路径与拆分前一致；新增模型域管理端点只改本类。仅集群内可达。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class ModelInternalAdminController {

    private final InternalAdminService internalAdminService;

    public ModelInternalAdminController(InternalAdminService internalAdminService) {
        this.internalAdminService = internalAdminService;
    }

    @GetMapping("/model-constants")
    public ResponseEntity<ResultMessage<Map<String, Object>>> modelConstants(@RequestParam(defaultValue = "1") int page,
                                                                            @RequestParam(defaultValue = "20") int pageSize) {
        return ok(internalAdminService.getModelConstants(page, pageSize));
    }

    @GetMapping("/model-init-params")
    public ResponseEntity<ResultMessage<Map<String, Object>>> modelInitParams(@RequestParam(defaultValue = "1") int page,
                                                                             @RequestParam(defaultValue = "20") int pageSize) {
        return ok(internalAdminService.getModelInitParams(page, pageSize));
    }

    @GetMapping("/model-init-params/mode/{gameMode}")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> modelInitParamsByMode(@PathVariable String gameMode) {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getModelInitParamsByMode(gameMode)));
    }

    @PatchMapping("/model-constants/{id}")
    public ResponseEntity<ResultMessage<Void>> updateModelConstant(@PathVariable Integer id,
                                                                   @RequestBody Map<String, Object> body) {
        return internalAdminService.updateModelConstant(id, body)
                ? ResponseEntity.ok(ResultMessage.success())
                : ResponseEntity.badRequest().body(ResultMessage.error("数据不存在"));
    }

    @PatchMapping("/model-init-params/{id}")
    public ResponseEntity<ResultMessage<Void>> updateModelInit(@PathVariable Integer id,
                                                               @RequestBody Map<String, Object> body) {
        return internalAdminService.updateModelInitParam(id, body)
                ? ResponseEntity.ok(ResultMessage.success())
                : ResponseEntity.badRequest().body(ResultMessage.error("数据不存在"));
    }

    @GetMapping("/user-model-adapt-logs")
    public ResponseEntity<ResultMessage<Map<String, Object>>> adaptLogs(@RequestParam(defaultValue = "1") int page,
                                                                        @RequestParam(defaultValue = "20") int pageSize,
                                                                        @RequestParam(required = false) Integer userId,
                                                                        @RequestParam(required = false) String gameMode,
                                                                        @RequestParam(required = false) String startDate,
                                                                        @RequestParam(required = false) String endDate) {
        return ok(internalAdminService.getAdaptLogs(page, pageSize, userId, gameMode, startDate, endDate));
    }

    @GetMapping("/user-model-adapt-logs/trend")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> adaptLogTrend(@RequestParam(required = false) Integer userId,
                                                                                  @RequestParam(required = false) String gameMode,
                                                                                  @RequestParam String startDate,
                                                                                  @RequestParam String endDate) {
        return ResponseEntity.ok(ResultMessage.success(
                internalAdminService.getAdaptLogTrend(userId, gameMode, startDate, endDate)));
    }

    @GetMapping("/user-model-params")
    public ResponseEntity<ResultMessage<Map<String, Object>>> userModelParams(@RequestParam(defaultValue = "1") int page,
                                                                              @RequestParam(defaultValue = "20") int pageSize,
                                                                              @RequestParam(required = false) Integer userId,
                                                                              @RequestParam(required = false) String gameMode) {
        return ok(internalAdminService.getUserModelParams(page, pageSize, userId, gameMode));
    }

    private ResponseEntity<ResultMessage<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseEntity.ok(ResultMessage.success(data));
    }
}
