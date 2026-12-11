package com.typinggame.dict.controller;

import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.service.DictionaryService;
import com.typinggame.dict.support.DictionaryViewMapper;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 开放读 API：系统词库目录（`/api/v1/open/dictionaries`）。
 *
 * <p>鉴权由网关 {@code OpenApiKeyFilter} 完成（X-API-Key + dictionary:read scope）；
 * 只暴露系统词库的元数据（含公开下载地址），不涉及任何用户自定义词库。
 */
@RestController
@RequestMapping("/api/v1/open/dictionaries")
public class OpenDictionaryController {

    private final DictionaryService dictionaryService;

    public OpenDictionaryController(DictionaryService dictionaryService) {
        this.dictionaryService = dictionaryService;
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<SystemDictionaryView>>> listSystemDictionaries() {
        List<SystemDictionaryView> dictionaries = dictionaryService.getSystemDictionaries()
                .stream()
                .map(DictionaryViewMapper::toSystemView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(dictionaries));
    }
}
