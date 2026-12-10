package com.typinggame.civ.controller;

import com.typinggame.civ.dto.CivTreeView;
import com.typinggame.civ.service.CivTreeService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文明树对外 API：公开只读，无需登录。
 */
@RestController
@RequestMapping("/api/v1/civ")
public class CivController {
    private final CivTreeService treeService;

    public CivController(CivTreeService treeService) {
        this.treeService = treeService;
    }

    /** 返回时代、领域与技术节点的完整快照。 */
    @GetMapping("/tree")
    public ResponseEntity<ResultMessage<CivTreeView>> tree() {
        return ResponseEntity.ok(ResultMessage.success(treeService.tree()));
    }
}
