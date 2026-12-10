package com.typinggame.chat.service.im;

import com.typinggame.dto.message.MessageDTO;

import java.util.Collection;
import java.util.Map;

/**
 * 即时消息下行端口：业务编排只依赖本接口，不感知 Redis 广播或本机投递的具体实现。
 * 传输实现（support.im.ImNotifier）负责落在 {@link com.typinggame.common.im.ImContracts#CHANNEL}。
 */
public interface ImEventBus {
    void pushMessage(Integer toUserId, MessageDTO message);

    void pushRead(Integer toUserId, Integer readerId);

    void pushRecall(Collection<Integer> userIds, String clientMsgId);

    void pushUnread(Integer toUserId, int count);

    void publish(Collection<Integer> targets, Map<String, Object> payload);
}
