package com.typinggame.game.domain.record.controller;

import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.game.GameRecordUploadResultDTO;
import com.typinggame.game.domain.record.dto.GameRecordView;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 对局记录公开入口契约：上传取登录身份，查询强制归属（F-04），出站统一转 RecordView。
 */
class GameRecordControllerTest {

    private static final Integer SELF_ID = 42;

    private final GameRecordService gameRecordService = mock(GameRecordService.class);
    private GameRecordController controller;

    @BeforeEach
    void setUp() {
        controller = new GameRecordController();
        ReflectionTestUtils.setField(controller, "gameRecordService", gameRecordService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadUsesAuthenticatedUser() {
        GameRecordUploadDTO request = new GameRecordUploadDTO();
        GameRecordUploadResultDTO result = new GameRecordUploadResultDTO();
        when(gameRecordService.saveRecord(SELF_ID, request)).thenReturn(result);

        assertSame(result, controller.uploadRecord(request).getBody().getData());
    }

    @Test
    void recordsWithoutUserIdUseAuthenticatedUser() {
        GameRecord record = record(1, SELF_ID);
        when(gameRecordService.getRecords(SELF_ID, "endless", 20, null, null)).thenReturn(List.of(record));

        List<GameRecordView> views = controller.getRecords(null, 20, "endless", null, null).getBody().getData();

        assertEquals(1, views.size());
        assertEquals(1, views.get(0).recordId());
    }

    @Test
    void recordsWithOwnUserIdAreAllowed() {
        Date start = new Date();
        when(gameRecordService.getRecords(SELF_ID, null, 5, start, null)).thenReturn(List.of());

        controller.getRecords(SELF_ID, 5, null, start, null);

        verify(gameRecordService).getRecords(SELF_ID, null, 5, start, null);
    }

    @Test
    void recordsRejectOtherUserId() {
        assertThrows(AccessDeniedException.class, () -> controller.getRecords(7, 20, null, null, null));
        verifyNoInteractions(gameRecordService);
    }

    @Test
    void detailQueriesByRequester() {
        GameRecord record = record(9, SELF_ID);
        when(gameRecordService.getRecordDetail(9L, SELF_ID)).thenReturn(record);

        assertEquals(9, controller.getRecordDetail(9L).getBody().getData().recordId());
    }

    @Test
    void bestRecordWithoutUserIdUsesAuthenticatedUser() {
        when(gameRecordService.getBestRecord(SELF_ID, "limit")).thenReturn(record(3, SELF_ID));

        assertEquals(3, controller.getBestRecord(null, "limit").getBody().getData().recordId());
    }

    @Test
    void bestRecordRejectsOtherUserId() {
        assertThrows(AccessDeniedException.class, () -> controller.getBestRecord(7, "endless"));
    }

    @Test
    void bestRecordMayBeAbsent() {
        when(gameRecordService.getBestRecord(SELF_ID, "endless")).thenReturn(null);

        assertNull(controller.getBestRecord(SELF_ID, "endless").getBody().getData());
    }

    private static GameRecord record(int recordId, int userId) {
        GameRecord record = new GameRecord();
        record.setRecordId(recordId);
        record.setUserId(userId);
        record.setGameMode("endless");
        record.setTotalScore(100);
        return record;
    }
}
