package com.typinggame.dict.controller;

import com.typinggame.dict.dto.CustomDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryWordView;
import com.typinggame.dict.service.DictionaryAdminService;
import com.typinggame.dict.support.DictionaryViewMapper;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 词库管理侧 API（经网关内部/管理通道）；出站为 View DTO。
 * 失败策略：服务层抛业务异常，由全局处理器转 ResultMessage。
 */
@RestController
@RequestMapping("/api/v1/internal/admin")
public class DictionaryAdminController {
    private final DictionaryAdminService dictionaryAdminService;

    public DictionaryAdminController(DictionaryAdminService dictionaryAdminService) {
        this.dictionaryAdminService = dictionaryAdminService;
    }

    @PostMapping("/system-dictionaries")
    public ResponseEntity<ResultMessage<SystemDictionaryView>> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toSystemView(dictionaryAdminService.createSystemDictionary(body))));
    }

    @PutMapping("/system-dictionaries/{dictId}")
    public ResponseEntity<ResultMessage<SystemDictionaryView>> update(
            @PathVariable Integer dictId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toSystemView(dictionaryAdminService.updateSystemDictionary(dictId, body))));
    }

    @PatchMapping("/system-dictionaries/{dictId}/active")
    public ResponseEntity<ResultMessage<SystemDictionaryView>> active(
            @PathVariable Integer dictId, @RequestBody Map<String, Object> body) {
        boolean active = Boolean.TRUE.equals(body.get("isActive")) || "true".equals(String.valueOf(body.get("isActive")));
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toSystemView(dictionaryAdminService.setSystemDictionaryActive(dictId, active))));
    }

    @DeleteMapping("/system-dictionaries/{dictId}")
    public ResponseEntity<ResultMessage<Void>> delete(@PathVariable Integer dictId) {
        dictionaryAdminService.deleteSystemDictionary(dictId);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @PostMapping("/system-dictionaries/import")
    public ResponseEntity<ResultMessage<Map<String, Object>>> importDictionary(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResultMessage.success(dictionaryAdminService.importSystemDictionary(body)));
    }

    @GetMapping("/system-dictionaries/{dictId}/export")
    public ResponseEntity<ResultMessage<Map<String, String>>> export(@PathVariable Integer dictId) {
        return ResponseEntity.ok(ResultMessage.success(Map.of(
                "filename", "dictionary-" + dictId + ".csv",
                "content", dictionaryAdminService.exportWords(dictId))));
    }

    @PostMapping("/system-dictionary-words")
    public ResponseEntity<ResultMessage<SystemDictionaryWordView>> createWord(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toWordView(dictionaryAdminService.createWord(body))));
    }

    @PutMapping("/system-dictionary-words/{wordId}")
    public ResponseEntity<ResultMessage<SystemDictionaryWordView>> updateWord(
            @PathVariable Integer wordId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toWordView(dictionaryAdminService.updateWord(wordId, body))));
    }

    @DeleteMapping("/system-dictionary-words/{wordId}")
    public ResponseEntity<ResultMessage<Void>> deleteWord(@PathVariable Integer wordId) {
        dictionaryAdminService.deleteWord(wordId);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @PatchMapping("/custom-dictionaries/{dictId}/visibility")
    public ResponseEntity<ResultMessage<CustomDictionaryView>> visibility(
            @PathVariable Integer dictId, @RequestBody Map<String, Object> body) {
        boolean isPublic = Boolean.TRUE.equals(body.get("isPublic")) || "true".equals(String.valueOf(body.get("isPublic")));
        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toCustomView(dictionaryAdminService.setCustomVisibility(dictId, isPublic))));
    }
}
