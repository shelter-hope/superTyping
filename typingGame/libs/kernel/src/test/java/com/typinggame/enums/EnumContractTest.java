package com.typinggame.enums;

import com.typinggame.dto.audit.UserAuditAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 内核枚举契约：跨服务共享的枚举解析方法一旦回归会同时影响多个服务，
 * 这里锁定前端字符串映射、数据库编码解析与未知值降级行为。
 */
class EnumContractTest {

    @Test
    void gameModeMapsClientStringsAndBack() {
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode(null));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("  "));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("endless"));
        assertEquals(GameMode.WORD_SOURCE, GameMode.fromClientMode(" DICTIONARY "));
        assertEquals(GameMode.LIMIT_TIME, GameMode.fromClientMode("limit"));
        assertEquals(GameMode.LIMIT_TIME, GameMode.fromClientMode("limit_time"));
        assertEquals(GameMode.LIMIT_TIME, GameMode.fromClientMode("LIMIT-TIME"));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("survival"));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("survival_challenge"));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("survival-challenge"));
        assertEquals(GameMode.ENDLESS_ADAPT, GameMode.fromClientMode("unknown"));

        assertEquals("endless", GameMode.ENDLESS_ADAPT.toClientMode());
        assertEquals("dictionary", GameMode.WORD_SOURCE.toClientMode());
        assertEquals("limit", GameMode.LIMIT_TIME.toClientMode());
        assertEquals("无尽适应模式", GameMode.ENDLESS_ADAPT.getDesc());
        assertEquals(3, GameMode.values().length);
    }

    @Test
    void friendRelationStatusResolvesCodeAndDesc() {
        assertNull(FriendRelationStatus.getByCode(null));
        assertEquals(FriendRelationStatus.PENDING, FriendRelationStatus.getByCode(0));
        assertEquals(FriendRelationStatus.FRIEND, FriendRelationStatus.getByCode(1));
        assertEquals(FriendRelationStatus.BLOCKED, FriendRelationStatus.getByCode(2));
        assertEquals(FriendRelationStatus.REJECTED, FriendRelationStatus.getByCode(3));
        assertNull(FriendRelationStatus.getByCode(99));

        assertNull(FriendRelationStatus.getByDesc(null));
        assertNull(FriendRelationStatus.getByDesc(""));
        assertEquals(FriendRelationStatus.PENDING, FriendRelationStatus.getByDesc("申请"));
        assertEquals(FriendRelationStatus.FRIEND, FriendRelationStatus.getByDesc("已成为"));
        assertEquals(FriendRelationStatus.BLOCKED, FriendRelationStatus.getByDesc("拉黑"));
        assertEquals(FriendRelationStatus.REJECTED, FriendRelationStatus.getByDesc("拒绝"));
        assertNull(FriendRelationStatus.getByDesc("未知状态"));

        assertEquals(0, FriendRelationStatus.PENDING.getCode());
        assertEquals("申请中", FriendRelationStatus.PENDING.getDesc());
    }

    @Test
    void notificationTypeResolvesCodeWithUnknownFallback() {
        assertNull(NotificationType.fromCode(null));
        assertEquals(NotificationType.FRIEND_REQUEST, NotificationType.fromCode(1));
        assertEquals(NotificationType.SYSTEM_ANNOUNCEMENT, NotificationType.fromCode(2));
        assertEquals(NotificationType.GAME_REWARD, NotificationType.fromCode(3));
        assertEquals(NotificationType.TASK_REMINDER, NotificationType.fromCode(4));
        assertEquals(NotificationType.EXCEPTION, NotificationType.fromCode(5));
        assertNull(NotificationType.fromCode(99));

        assertEquals(NotificationType.SYSTEM_ANNOUNCEMENT, NotificationType.defaultType());
        assertEquals(1, NotificationType.FRIEND_REQUEST.getCode());
        assertEquals("好友申请", NotificationType.FRIEND_REQUEST.getLabel());
    }

    @Test
    void readStatusTreatsNullAndZeroUnreadAsRead() {
        assertEquals(ReadStatus.READ, ReadStatus.getByUnreadCount(null));
        assertEquals(ReadStatus.READ, ReadStatus.getByUnreadCount(0));
        assertEquals(ReadStatus.UNREAD, ReadStatus.getByUnreadCount(2));
        assertEquals(0, ReadStatus.UNREAD.getCode());
        assertEquals("未读", ReadStatus.UNREAD.getDesc());
    }

    @Test
    void configLayerKeepsOverrideOrder() {
        assertEquals("USER", ConfigLayer.values()[0].name());
        assertEquals("MODE", ConfigLayer.values()[1].name());
        assertEquals("PLATFORM", ConfigLayer.values()[2].name());
        assertEquals("DEFAULT", ConfigLayer.values()[3].name());
    }

    @Test
    void userAuditActionValuesMatchAuditContract() {
        assertEquals(5, UserAuditAction.values().length);
        assertEquals(UserAuditAction.PASSWORD_CHANGE, UserAuditAction.valueOf("PASSWORD_CHANGE"));
        assertEquals(UserAuditAction.MFA_DISABLE, UserAuditAction.valueOf("MFA_DISABLE"));
    }
}
