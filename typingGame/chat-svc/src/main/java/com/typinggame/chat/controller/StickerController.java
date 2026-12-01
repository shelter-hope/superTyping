package com.typinggame.chat.controller;

import com.typinggame.chat.dto.StickerDTO;
import com.typinggame.chat.service.application.StickerService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户自定义表情包公开 API：列表 / 收藏 / 移除 / 排序。
 * 收藏校验（附件归属与 kind）在 StickerService 内完成，
 * IllegalArgumentException 由全局异常处理器统一转 400。
 */
@RestController
@RequestMapping("/api/v1/stickers")
public class StickerController {

    private final StickerService stickerService;

    public StickerController(StickerService stickerService) {
        this.stickerService = stickerService;
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<StickerDTO>>> listMy() {
        return ResponseEntity.ok(ResultMessage.success(stickerService.listMy(getCurrentUserId())));
    }

    /** 收藏表情包：attachmentId 为本人上传的 kind=8 附件；重复收藏幂等返回既有行。 */
    @PostMapping("/{attachmentId}")
    public ResponseEntity<ResultMessage<StickerDTO>> add(@PathVariable Integer attachmentId) {
        return ResponseEntity.ok(ResultMessage.success(stickerService.add(getCurrentUserId(), attachmentId)));
    }

    @DeleteMapping("/{stickerId}")
    public ResponseEntity<ResultMessage<Boolean>> remove(@PathVariable Integer stickerId) {
        return ResponseEntity.ok(ResultMessage.success(stickerService.remove(getCurrentUserId(), stickerId)));
    }

    /** 重排序：body 为 attachmentId 数组，按数组顺序重写 sort_order。 */
    @PutMapping("/order")
    public ResponseEntity<ResultMessage<Boolean>> reorder(@RequestBody List<Integer> attachmentIds) {
        return ResponseEntity.ok(ResultMessage.success(stickerService.reorder(getCurrentUserId(), attachmentIds)));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
