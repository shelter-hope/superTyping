package com.typinggame.game.domain.stats.controller;

import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.game.domain.stats.dto.CharacterStatsView;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.support.GameViewMapper;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 字符级统计公开 API；出站为 CharacterStatsView。
 */
@RestController
@RequestMapping("/api/v1/stats/character")
public class CharacterStatsController {

    private final CharacterStatsService characterStatsService;

    public CharacterStatsController(CharacterStatsService characterStatsService) {
        this.characterStatsService = characterStatsService;
    }

    @PostMapping("/batch")
    public ResponseEntity<ResultMessage<Void>> batchUpdate(@Valid @RequestBody CharacterStatsBatchUpdateDTO batchDTO) {
        characterStatsService.batchUpdate(getCurrentUserId(), batchDTO);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<CharacterStatsView>>> getMyStats() {
        List<CharacterStatsView> views = characterStatsService.getUserStats(getCurrentUserId())
                .stream()
                .map(GameViewMapper::toStatsView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(views));
    }

    @GetMapping("/weak")
    public ResponseEntity<ResultMessage<List<CharacterStatsView>>> getWeakChars(
            @RequestParam(value = "limit", defaultValue = "10") int limit) {
        List<CharacterStatsView> views = characterStatsService.getWeakChars(getCurrentUserId(), limit)
                .stream()
                .map(GameViewMapper::toStatsView)
                .toList();
        return ResponseEntity.ok(ResultMessage.success(views));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
