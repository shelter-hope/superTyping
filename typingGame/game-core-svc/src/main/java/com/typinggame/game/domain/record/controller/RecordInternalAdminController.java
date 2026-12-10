package com.typinggame.game.domain.record.controller;

import com.typinggame.game.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 对局记录域的 internal admin 端点：记录查询/修补/删除、用户对局数据清空、怪物数据与字符串父链。
 * 路径与拆分前完全一致；新增记录域管理端点只改本类，不再膨胀跨域聚合 controller。
 * 仅集群内可达（网关对 /internal/ 返回 404）。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class RecordInternalAdminController {

    private final InternalAdminService internalAdminService;

    public RecordInternalAdminController(InternalAdminService internalAdminService) {
        this.internalAdminService = internalAdminService;
    }

    @GetMapping("/game-records")
    public ResponseEntity<ResultMessage<Map<String, Object>>> gameRecords(@RequestParam(defaultValue = "1") int page,
                                                                         @RequestParam(defaultValue = "20") int pageSize,
                                                                         @RequestParam(required = false) Integer userId,
                                                                         @RequestParam(required = false) String gameMode) {
        return ok(internalAdminService.getGameRecords(page, pageSize, userId, gameMode));
    }

    @PatchMapping("/game-records/{recordId}")
    public ResponseEntity<ResultMessage<Void>> updateGameRecord(@PathVariable Integer recordId,
                                                                @RequestBody Map<String, Object> updates) {
        return internalAdminService.updateGameRecord(recordId, updates)
                ? ResponseEntity.ok(ResultMessage.success())
                : ResponseEntity.badRequest().body(ResultMessage.error("记录不存在"));
    }

    @DeleteMapping("/game-records/{recordId}")
    public ResponseEntity<ResultMessage<Void>> deleteGameRecord(@PathVariable Integer recordId) {
        internalAdminService.deleteGameRecord(recordId);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @DeleteMapping("/users/{userId}/game-data")
    public ResponseEntity<ResultMessage<Void>> deleteUserGameData(@PathVariable Integer userId) {
        internalAdminService.deleteUserGameData(userId);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @GetMapping("/monster-data")
    public ResponseEntity<ResultMessage<Map<String, Object>>> monsterData(@RequestParam Integer recordId,
                                                                         @RequestParam(defaultValue = "1") int page,
                                                                         @RequestParam(defaultValue = "100") int pageSize) {
        return ok(internalAdminService.getMonsterData(recordId, page, pageSize));
    }

    @GetMapping("/string-parents")
    public ResponseEntity<ResultMessage<Map<String, Object>>> stringParents(@RequestParam(defaultValue = "1") int page,
                                                                            @RequestParam(defaultValue = "20") int pageSize,
                                                                            @RequestParam(required = false) Integer userId) {
        return ok(internalAdminService.getStringParents(page, pageSize, userId));
    }

    private ResponseEntity<ResultMessage<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseEntity.ok(ResultMessage.success(data));
    }
}
