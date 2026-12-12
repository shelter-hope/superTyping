package com.typinggame.chat.support.im;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.chat.service.MessageService;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.chat.support.client.UserSvcFriendsClient;
import com.typinggame.common.im.ImContracts;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * /ws/im 帧处理契约：鉴权状态（含短 TTL 缓存）、限流、PING/ACK/TYPING/CHAT 分支、
 * 发送异常与连接关闭的在线状态维护，以及空闲连接清理。
 */
@ExtendWith(MockitoExtension.class)
class OvernightImWebSocketHandlerTest {

    @Mock
    private ImSessionRegistry sessionRegistry;
    @Mock
    private MessageService messageService;
    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private UserSvcFriendsClient userSvcFriendsClient;
    @Mock
    private ImEventBus imEventBus;
    @Mock
    private PresenceStore presenceStore;
    @Mock
    private RedisRateLimiter rateLimiter;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private OvernightImWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new OvernightImWebSocketHandler(sessionRegistry, messageService, userProfileClient,
                userSvcFriendsClient, imEventBus, presenceStore, objectMapper, rateLimiter);
    }

    @Test
    void connectRegistersSessionAndPublishesPresence() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(userSvcFriendsClient.findFriendIds(7)).thenReturn(List.of(8));

        handler.afterConnectionEstablished(session);

        verify(sessionRegistry).add(7, session);
        verify(presenceStore).markOnline(7);
        verify(imEventBus).publish(eq(List.of(8)), argThat(payload ->
                ImContracts.TYPE_PRESENCE.equals(payload.get("type"))
                        && Boolean.TRUE.equals(payload.get("online"))));
        assertThat(session.getAttributes()).containsKey(OvernightImWebSocketHandler.LAST_SEEN);
    }

    @Test
    void connectRejectsAnonymousSession() throws Exception {
        WebSocketSession session = mockSession(Map.of());

        handler.afterConnectionEstablished(session);

        verify(session).close();
        verify(sessionRegistry, never()).add(any(), any());
        verify(presenceStore, never()).markOnline(any());
    }

    @Test
    void connectRejectsDisabledUser() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(OvernightImWebSocketHandler.STATUS_DISABLED));

        handler.afterConnectionEstablished(session);

        verify(session).close();
        verify(sessionRegistry, never()).add(any(), any());
    }

    @Test
    void statusIsCachedWithinShortTtl() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(null));

        handler.afterConnectionEstablished(session);
        handler.afterConnectionEstablished(session);

        // 两次连接都在 TTL 内，只应回源一次；status=null 视为正常
        verify(userProfileClient, times(1)).fetchProfile(7);
        verify(sessionRegistry, times(2)).add(7, session);
    }

    @Test
    void pingRepliesPongOnSameSession() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"PING\"}"));

        verify(presenceStore).markOnline(7);
        verify(sessionRegistry).sendToSession(eq(7), eq("s1"), argThat(payload ->
                payload.contains(ImContracts.TYPE_PONG)));
        verify(rateLimiter, never()).allow(any(), anyLong());
    }

    @Test
    void ackFrameIsIgnoredBeforeRateLimit() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));

        handler.handleTextMessage(session, new TextMessage("{\"action\":\"ack\"}"));

        verify(rateLimiter, never()).allow(any(), anyLong());
        verify(session, never()).sendMessage(any());
    }

    @Test
    void rateLimitedFrameReturnsError() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(rateLimiter.allow(eq(7), anyLong())).thenReturn(false);

        handler.handleTextMessage(session, new TextMessage(
                "{\"action\":\"chat\",\"receiverId\":8,\"content\":\"hi\",\"clientMsgId\":\"c1\"}"));

        JsonNode payload = singleSentPayload(session);
        assertThat(payload.get("type").asText()).isEqualTo(ImContracts.TYPE_ERROR);
        assertThat(payload.get("message").asText()).isEqualTo("发送过于频繁");
        assertThat(payload.get("clientMsgId").asText()).isEqualTo("c1");
        verify(messageService, never()).sendMessage(any(), any(), any(), any(), any(), any());
    }

    @Test
    void typingFrameIsBroadcastToReceiver() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(rateLimiter.allow(eq(7), anyLong())).thenReturn(true);

        handler.handleTextMessage(session, new TextMessage(
                "{\"action\":\"typing\",\"receiverId\":8,\"typing\":true}"));

        ArgumentCaptor<Map<String, Object>> captor = mapCaptor();
        verify(imEventBus).publish(eq(List.of(8)), captor.capture());
        assertThat(captor.getValue()).containsEntry("type", ImContracts.TYPE_TYPING)
                .containsEntry("userId", 7)
                .containsEntry("typing", true);
    }

    @Test
    void singleChatPersistsMessageAndAcksClient() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(rateLimiter.allow(eq(7), anyLong())).thenReturn(true);
        MessageDTO saved = new MessageDTO();
        saved.setId(11);
        saved.setServerSeq(5);
        when(messageService.sendMessage(7, 8, "hi", "text", "c1", null)).thenReturn(saved);

        handler.handleTextMessage(session, new TextMessage(
                "{\"action\":\"chat\",\"receiverId\":8,\"content\":\"hi\",\"clientMsgId\":\"c1\"}"));

        JsonNode payload = singleSentPayload(session);
        assertThat(payload.get("type").asText()).isEqualTo(ImContracts.TYPE_ACK);
        assertThat(payload.get("clientMsgId").asText()).isEqualTo("c1");
        assertThat(payload.get("id").asInt()).isEqualTo(11);
        assertThat(payload.get("serverSeq").asInt()).isEqualTo(5);
    }

    @Test
    void groupChatParsesMentionsAndFansOut() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(rateLimiter.allow(eq(7), anyLong())).thenReturn(true);
        MessageDTO saved = new MessageDTO();
        saved.setId(12);
        when(messageService.sendGroupMessage(7, 3, "yo", "text", null, null, List.of(9, 10), true))
                .thenReturn(saved);

        handler.handleTextMessage(session, new TextMessage(
                "{\"action\":\"chat\",\"groupId\":3,\"content\":\"yo\","
                        + "\"mentionUserIds\":[9,\"x\",10],\"mentionAll\":true}"));

        JsonNode payload = singleSentPayload(session);
        assertThat(payload.get("type").asText()).isEqualTo(ImContracts.TYPE_ACK);
        assertThat(payload.get("serverSeq").asInt()).isZero();
    }

    @Test
    void illegalArgumentFromServiceIsReturnedAsError() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));
        when(rateLimiter.allow(eq(7), anyLong())).thenReturn(true);
        when(messageService.sendMessage(7, 8, "hi", "text", "c1", null))
                .thenThrow(new IllegalArgumentException("内容不能为空"));

        handler.handleTextMessage(session, new TextMessage(
                "{\"action\":\"chat\",\"receiverId\":8,\"content\":\"hi\",\"clientMsgId\":\"c1\"}"));

        JsonNode payload = singleSentPayload(session);
        assertThat(payload.get("type").asText()).isEqualTo(ImContracts.TYPE_ERROR);
        assertThat(payload.get("message").asText()).isEqualTo("内容不能为空");
    }

    @Test
    void malformedFrameIsSilentlyIgnored() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));

        handler.handleTextMessage(session, new TextMessage("not-json"));

        verify(session, never()).sendMessage(any());
    }

    @Test
    void transportErrorMarksUserOfflineWhenLastSessionGone() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(sessionRegistry.online(7)).thenReturn(false);
        when(userSvcFriendsClient.findFriendIds(7)).thenReturn(List.of(8));

        handler.handleTransportError(session, new IllegalStateException("boom"));

        verify(sessionRegistry).remove(7, session);
        verify(presenceStore).markOffline(7);
        verify(imEventBus).publish(eq(List.of(8)), argThat(payload ->
                ImContracts.TYPE_PRESENCE.equals(payload.get("type"))
                        && Boolean.FALSE.equals(payload.get("online"))));
    }

    @Test
    void connectionClosedKeepsPresenceWhenOtherSessionsRemain() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(sessionRegistry.online(7)).thenReturn(true);

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        verify(sessionRegistry).remove(7, session);
        verify(presenceStore, never()).markOffline(7);
    }

    @Test
    void sweepIdleClosesStaleSessionsAndEvictsStatusCache() throws Exception {
        WebSocketSession session = sessionWithUser(7);
        when(sessionRegistry.userIds()).thenReturn(Set.of(7));
        when(sessionRegistry.sessions(7)).thenReturn(Set.of(session));
        when(userProfileClient.fetchProfile(7)).thenReturn(profile(1));

        handler.afterConnectionEstablished(session);
        // 连接时写入的是真实时间戳，这里回拨以模拟长时间无帧
        session.getAttributes().put(OvernightImWebSocketHandler.LAST_SEEN, 1_000L);
        handler.sweepIdle(System.currentTimeMillis() + 60_000L, 500L);
        handler.afterConnectionEstablished(session);

        verify(session).close();
        // 缓存已被清理，第二次连接必须重新回源
        verify(userProfileClient, times(2)).fetchProfile(7);
    }

    private WebSocketSession sessionWithUser(Integer userId) throws Exception {
        return mockSession(userId == null ? Map.of() : Map.of(ImHandshakeInterceptor.USER_ID_ATTR, userId));
    }

    @SuppressWarnings("unchecked")
    private WebSocketSession mockSession(Map<String, Object> attributes) throws Exception {
        WebSocketSession session = org.mockito.Mockito.mock(WebSocketSession.class);
        Map<String, Object> mutableAttributes = new HashMap<>(attributes);
        lenient().when(session.getAttributes()).thenReturn(mutableAttributes);
        lenient().when(session.getId()).thenReturn("s1");
        lenient().when(session.isOpen()).thenReturn(true);
        return session;
    }

    private UserProfileDTO profile(Integer status) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setStatus(status);
        return profile;
    }

    private JsonNode singleSentPayload(WebSocketSession session) throws Exception {
        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(session).sendMessage(captor.capture());
        return objectMapper.readTree(captor.getValue().getPayload());
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Map<String, Object>> mapCaptor() {
        return ArgumentCaptor.forClass(Map.class);
    }
}
