package com.typinggame.dict.controller;

import com.typinggame.common.file.FilePolicy;
import com.typinggame.dict.dto.CustomDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.support.DictionaryViewMapper;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import com.typinggame.dict.service.DictionaryService;
import com.typinggame.dto.dictionary.DictionaryCreateDTO;
import com.typinggame.vo.ResultMessage;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 词库公开 API：系统/自定义词库列表与上传；出站为 *View DTO，不暴露 JPA 实体。
 */
@RestController
@RequestMapping("/api/v1/dictionaries")
public class DictionaryController {

    private final DictionaryService dictionaryService;
    private final DictionaryFileStore dictionaryFileStore;

    public DictionaryController(DictionaryService dictionaryService, DictionaryFileStore dictionaryFileStore) {
        this.dictionaryService = dictionaryService;
        this.dictionaryFileStore = dictionaryFileStore;
    }

    /** 按文件名下载词库文件（内容由 FileStore 解析路径，响应类型走统一 MIME 表）。 */
    @GetMapping("/files/{name}")
    public ResponseEntity<Resource> file(@PathVariable String name) {
        FileSystemResource resource = new FileSystemResource(dictionaryFileStore.resolve(name));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType(FilePolicy.mediaTypeFor(FilePolicy.extensionOf(name))))
                .body(resource);
    }

    @GetMapping("/system")
    public ResponseEntity<ResultMessage<List<SystemDictionaryView>>> getSystemDictionaries() {
        List<SystemDictionaryView> dicts = dictionaryService.getSystemDictionaries()
                .stream()
                .map(DictionaryViewMapper::toSystemView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(dicts));
    }

    @GetMapping("/custom")
    public ResponseEntity<ResultMessage<List<CustomDictionaryView>>> getUserDictionaries() {
        Integer userId = getCurrentUserId();
        List<CustomDictionaryView> dicts = dictionaryService.getUserDictionaries(userId)
                .stream()
                .map(DictionaryViewMapper::toCustomView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(dicts));
    }

    @PostMapping(value = "/custom", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResultMessage<CustomDictionaryView>> createCustomDictionary(
            @RequestParam("name") String name,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "isPublic", defaultValue = "false") Boolean isPublic,
            @RequestParam("file") MultipartFile file) {

        Integer userId = getCurrentUserId();
        DictionaryCreateDTO dto = new DictionaryCreateDTO();
        dto.setName(name);
        dto.setDescription(description);
        dto.setIsPublic(isPublic);

        return ResponseEntity.ok(ResultMessage.success(
                DictionaryViewMapper.toCustomView(dictionaryService.createCustomDictionary(userId, dto, file))));
    }

    @DeleteMapping("/custom/{id}")
    public ResponseEntity<ResultMessage<Boolean>> deleteCustomDictionary(@PathVariable("id") Integer id) {
        Integer userId = getCurrentUserId();
        boolean result = dictionaryService.deleteCustomDictionary(userId, id);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
