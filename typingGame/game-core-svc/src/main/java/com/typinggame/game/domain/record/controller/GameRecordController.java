package com.typinggame.game.domain.record.controller;

import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.game.GameRecordUploadResultDTO;
import com.typinggame.game.domain.record.dto.GameRecordView;
import com.typinggame.game.domain.record.service.GameRecordService;
import com.typinggame.game.support.GameViewMapper;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Date;
import java.util.List;

/**
 * 对局记录公开 API：上传与查询；列表/详情出站为 GameRecordView。
 */
@RestController
@RequestMapping("/api/v1/game")
public class GameRecordController {

    @Autowired
    private GameRecordService gameRecordService;

    @PostMapping("/records")
    public ResponseEntity<ResultMessage<GameRecordUploadResultDTO>> uploadRecord(
            @Valid @RequestBody GameRecordUploadDTO recordDTO) {
        Integer userId = getCurrentUserId();
        GameRecordUploadResultDTO result = gameRecordService.saveRecord(userId, recordDTO);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    @GetMapping("/records")
    public ResponseEntity<ResultMessage<List<GameRecordView>>> getRecords(
            @RequestParam(name = "userId", required = false) Integer userId,
            @RequestParam(name = "limit", defaultValue = "20") Integer limit,
            @RequestParam(name = "mode", required = false) String mode,
            @RequestParam(name = "startDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Date startDate,
            @RequestParam(name = "endDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Date endDate) {
        // 记录归属校验：只允许查询本人数据，避免任意登录用户按 userId 读取他人对局（F-04）
        if (userId == null) {
            userId = getCurrentUserId();
        } else {
            ensureSelf(userId);
        }
        List<GameRecordView> records = gameRecordService.getRecords(userId, mode, limit, startDate, endDate)
                .stream()
                .map(GameViewMapper::toRecordView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(records));
    }

    @GetMapping("/records/{id}")
    public ResponseEntity<ResultMessage<GameRecordView>> getRecordDetail(@PathVariable Long id) {
        return ResponseEntity.ok(ResultMessage.success(
                GameViewMapper.toRecordView(gameRecordService.getRecordDetail(id, getCurrentUserId()))));
    }

    @GetMapping("/best")
    public ResponseEntity<ResultMessage<GameRecordView>> getBestRecord(
            @RequestParam(required = false) Integer userId,
            @RequestParam(defaultValue = "endless") String mode) {
        if (userId == null) {
            userId = getCurrentUserId();
        } else {
            ensureSelf(userId);
        }
        return ResponseEntity.ok(ResultMessage.success(
                GameViewMapper.toRecordView(gameRecordService.getBestRecord(userId, mode))));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }

    private void ensureSelf(Integer userId) {
        if (!getCurrentUserId().equals(userId)) {
            throw new AccessDeniedException("只能查询本人的对局记录");
        }
    }
}
