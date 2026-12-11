package com.typinggame.game.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.service.PersonalDataExportService;
import com.typinggame.game.support.client.UserProfileClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalDataExportServiceImplTest {

    @Mock
    private GameRecordQueryService gameRecordQueryService;
    @Mock
    private CharacterStatsService characterStatsService;
    @Mock
    private UserProfileClient userProfileClient;

    private PersonalDataExportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PersonalDataExportServiceImpl(gameRecordQueryService, characterStatsService,
                userProfileClient, new ObjectMapper());
    }

    @Test
    void exportsStableJsonSchema() throws Exception {
        when(gameRecordQueryService.findRecentByUser(7, 5000)).thenReturn(List.of(record("classic")));
        when(userProfileClient.fetchProfile(7)).thenReturn(UserProfileDTO.builder()
                .userId(7).username("alice").nickname("Alice").signature("hi").build());
        when(characterStatsService.getUserStats(7)).thenReturn(List.of(charStats()));

        PersonalDataExportService.ExportFile file = service.export(7, "json");

        assertThat(file.contentType()).contains("application/json");
        assertThat(file.filename()).startsWith("keydom-personal-data-7-").endsWith(".json");
        JsonNode root = new ObjectMapper().readTree(file.content());
        assertThat(root.path("schemaVersion").asInt()).isEqualTo(1);
        assertThat(root.path("userId").asInt()).isEqualTo(7);
        assertThat(root.path("profile").path("username").asText()).isEqualTo("alice");
        assertThat(root.path("records").get(0).path("playedAt").asText()).isEqualTo("2026-12-10T10:00:00Z");
        assertThat(root.path("records").get(0).path("errorCount").asInt()).isEqualTo(5);
        assertThat(root.path("charStats").get(0).path("charValue").asText()).isEqualTo("a");
    }

    @Test
    void exportsCsvWithBomAndEscapedFields() {
        when(gameRecordQueryService.findRecentByUser(7, 5000)).thenReturn(List.of(record("endless,special")));

        PersonalDataExportService.ExportFile file = service.export(7, "CSV");

        assertThat(file.contentType()).contains("text/csv");
        assertThat(file.filename()).endsWith(".csv");
        assertThat(file.content()[0]).isEqualTo((byte) 0xEF);
        String text = new String(file.content(), 3, file.content().length - 3, StandardCharsets.UTF_8);
        assertThat(text).startsWith("recordId,gameMode,totalChars,correctChars,errorCount,avgSpeed,peakSpeed,"
                + "avgAccuracy,peakAccuracy,totalScore,roundNum,gameDuration,playedAt");
        assertThat(text).contains("\"endless,special\"");
    }

    @Test
    void rejectsUnknownFormat() {
        assertThatThrownBy(() -> service.export(7, "xml"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(400);
    }

    @Test
    void rejectsMissingUser() {
        assertThatThrownBy(() -> service.export(null, "json"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(401);
    }

    private GameRecord record(String gameMode) {
        GameRecord record = new GameRecord();
        record.setRecordId(100);
        record.setUserId(7);
        record.setGameMode(gameMode);
        record.setTotalChars(100);
        record.setCorrectChars(95);
        record.setAvgSpeed(new BigDecimal("120.5"));
        record.setPeakSpeed(new BigDecimal("180.0"));
        record.setAvgAccuracy(new BigDecimal("96.0"));
        record.setPeakAccuracy(new BigDecimal("99.0"));
        record.setTotalScore(90);
        record.setRoundNum(3);
        record.setGameDuration(60);
        record.setCreateTime(Date.from(Instant.parse("2026-12-10T10:00:00Z")));
        return record;
    }

    private CharacterStats charStats() {
        CharacterStats stats = new CharacterStats();
        stats.setCharValue("a");
        stats.setCharType("letter");
        stats.setTotalAttempts(50);
        stats.setCorrectAttempts(48);
        stats.setErrorCount(2);
        stats.setAverageAccuracy(new BigDecimal("96.0"));
        stats.setRecentAccuracy(new BigDecimal("97.0"));
        return stats;
    }
}
