package com.typinggame.game.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.service.PersonalDataExportService;
import com.typinggame.game.service.export.PersonalDataExport;
import com.typinggame.game.support.client.UserProfileClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 个人数据导出实现：只读组装对局、字符统计与公开档案，不写入任何数据。
 * 导出对局上限 5000 局，避免一次请求拖垮数据库或内存。
 */
@Service
public class PersonalDataExportServiceImpl implements PersonalDataExportService {

    private static final int MAX_RECORDS = 5000;
    private static final String CSV_CONTENT_TYPE = "text/csv;charset=UTF-8";
    private static final String JSON_CONTENT_TYPE = "application/json;charset=UTF-8";
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final String CSV_HEADER =
            "recordId,gameMode,totalChars,correctChars,errorCount,avgSpeed,peakSpeed,"
                    + "avgAccuracy,peakAccuracy,totalScore,roundNum,gameDuration,playedAt";
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter ISO_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneId.of("UTC"));

    private final GameRecordQueryService gameRecordQueryService;
    private final CharacterStatsService characterStatsService;
    private final UserProfileClient userProfileClient;
    private final ObjectMapper objectMapper;

    public PersonalDataExportServiceImpl(GameRecordQueryService gameRecordQueryService,
                                         CharacterStatsService characterStatsService,
                                         UserProfileClient userProfileClient,
                                         ObjectMapper objectMapper) {
        this.gameRecordQueryService = gameRecordQueryService;
        this.characterStatsService = characterStatsService;
        this.userProfileClient = userProfileClient;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public ExportFile export(Integer userId, String format) {
        if (userId == null) {
            throw BusinessException.unauthorized("未获取到登录用户");
        }
        boolean csv = "csv".equalsIgnoreCase(format == null ? "" : format.trim());
        boolean json = format == null || "json".equalsIgnoreCase(format.trim());
        if (!csv && !json) {
            throw BusinessException.badRequest("仅支持 json 或 csv 导出");
        }
        List<GameRecord> records = gameRecordQueryService.findRecentByUser(userId, MAX_RECORDS);
        String timestamp = FILE_TIME.format(Instant.now());
        if (csv) {
            return new ExportFile(toCsv(records), CSV_CONTENT_TYPE,
                    "keydom-personal-data-" + userId + "-" + timestamp + ".csv");
        }
        return new ExportFile(toJson(userId, records), JSON_CONTENT_TYPE,
                "keydom-personal-data-" + userId + "-" + timestamp + ".json");
    }

    private byte[] toJson(Integer userId, List<GameRecord> records) {
        UserProfileDTO profile = userProfileClient.fetchProfile(userId);
        List<PersonalDataExport.CharStatItem> charStats = characterStatsService.getUserStats(userId).stream()
                .map(this::toCharStat)
                .toList();
        PersonalDataExport payload = new PersonalDataExport(
                PersonalDataExport.SCHEMA_VERSION,
                ISO_TIME.format(Instant.now()),
                userId,
                profile == null ? null : new PersonalDataExport.Profile(
                        profile.getUsername(), profile.getNickname(), profile.getSignature()),
                records.stream().map(this::toRecordItem).toList(),
                charStats);
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(payload);
        } catch (JsonProcessingException e) {
            throw BusinessException.internalError("个人数据序列化失败");
        }
    }

    private byte[] toCsv(List<GameRecord> records) {
        StringBuilder builder = new StringBuilder(CSV_HEADER).append("\r\n");
        for (GameRecord record : records) {
            PersonalDataExport.RecordItem item = toRecordItem(record);
            builder.append(csv(item.recordId()))
                    .append(',').append(csv(item.gameMode()))
                    .append(',').append(csv(item.totalChars()))
                    .append(',').append(csv(item.correctChars()))
                    .append(',').append(csv(item.errorCount()))
                    .append(',').append(csv(item.avgSpeed()))
                    .append(',').append(csv(item.peakSpeed()))
                    .append(',').append(csv(item.avgAccuracy()))
                    .append(',').append(csv(item.peakAccuracy()))
                    .append(',').append(csv(item.totalScore()))
                    .append(',').append(csv(item.roundNum()))
                    .append(',').append(csv(item.gameDuration()))
                    .append(',').append(csv(item.playedAt()))
                    .append("\r\n");
        }
        byte[] body = builder.toString().getBytes(StandardCharsets.UTF_8);
        byte[] content = new byte[UTF8_BOM.length + body.length];
        System.arraycopy(UTF8_BOM, 0, content, 0, UTF8_BOM.length);
        System.arraycopy(body, 0, content, UTF8_BOM.length, body.length);
        return content;
    }

    private PersonalDataExport.RecordItem toRecordItem(GameRecord record) {
        int totalChars = nullSafe(record.getTotalChars());
        int correctChars = nullSafe(record.getCorrectChars());
        return new PersonalDataExport.RecordItem(
                record.getRecordId(),
                record.getGameMode(),
                record.getTotalChars(),
                record.getCorrectChars(),
                Math.max(0, totalChars - correctChars),
                record.getAvgSpeed(),
                record.getPeakSpeed(),
                record.getAvgAccuracy(),
                record.getPeakAccuracy(),
                record.getTotalScore(),
                record.getRoundNum(),
                record.getGameDuration(),
                record.getCreateTime() == null ? null : ISO_TIME.format(record.getCreateTime().toInstant()));
    }

    private PersonalDataExport.CharStatItem toCharStat(CharacterStats stats) {
        return new PersonalDataExport.CharStatItem(
                stats.getCharValue(),
                stats.getCharType(),
                stats.getTotalAttempts(),
                stats.getCorrectAttempts(),
                stats.getErrorCount(),
                stats.getAverageAccuracy(),
                stats.getRecentAccuracy());
    }

    private int nullSafe(Integer value) {
        return value == null ? 0 : value;
    }

    /** CSV 字段转义：含逗号、引号、换行时用双引号包裹并转义内部引号。 */
    private String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }
}
