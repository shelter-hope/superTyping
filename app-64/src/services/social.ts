/**
 * social 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 * 覆盖好友、单聊/群聊消息、转发、搜索定位、免打扰与自定义表情包。
 */
import { apiClient, LONG_REQUEST_TIMEOUT_MS } from '@/db/client';
import type {
  FriendResponseDTO,
  FriendRequestDTO,
  MessageDTO,
  GroupDTO,
  GroupMemberDTO,
  StickerDTO,
} from '@/types/database';

export async function getFriendList(): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends');
  return response.data.data || [];
}

export async function searchUsers(keyword: string): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends/search', {
    params: { keyword }
  });
  return response.data.data || [];
}

export async function sendFriendRequest(receiverId: number, applyMessage?: string): Promise<FriendRequestDTO> {
  const response = await apiClient.post('/friends/request', null, {
    params: { receiverId, applyMessage: applyMessage?.trim() || undefined }
  });
  return response.data.data;
}

export async function handleFriendRequest(requestId: number, status: 'accepted' | 'rejected'): Promise<boolean> {
  const response = await apiClient.patch(`/friends/request/${requestId}`, null, {
    params: { status }
  });
  return response.data.data;
}

export async function getFriendRequests(): Promise<FriendRequestDTO[]> {
  const response = await apiClient.get('/friends/request');
  return response.data.data || [];
}

export async function deleteFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.delete(`/friends/${friendId}`);
  return response.data.data;
}

export async function blockFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.post(`/friends/${friendId}/block`);
  return response.data.data;
}

export async function unblockFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.delete(`/friends/${friendId}/block`);
  return response.data.data;
}

export async function getBlockedFriends(): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends/blocked');
  return response.data.data || [];
}

export async function getConversations(): Promise<MessageDTO[]> {
  const response = await apiClient.get('/messages/conversations');
  return response.data.data || [];
}

export async function getConversationMessages(conversationId: number, page = 0, size = 20): Promise<MessageDTO[]> {
  const response = await apiClient.get(`/messages/conversation/${conversationId}`, {
    params: { page, size }
  });
  return response.data.data || [];
}

export async function getMessagesByFriend(friendId: number, offset = 0, beforeId?: number): Promise<MessageDTO[]> {
  const response = await apiClient.get('/messages', {
    params: beforeId ? { friendId, beforeId, limit: 20 } : { friendId, offset }
  });
  return response.data.data || [];
}

/** 会话游标历史（单聊/群聊通用）：beforeId 缺省返回最新一页。 */
export async function getConversationMessagesBefore(
  conversationId: number,
  beforeId?: number,
  limit = 20
): Promise<MessageDTO[]> {
  const response = await apiClient.get(`/messages/conversation/${conversationId}/before`, {
    params: { beforeId, limit },
  });
  return response.data.data || [];
}

/** 整会话已读（单聊/群聊通用），清除未读与 @我 红点。 */
export async function markConversationRead(conversationId: number): Promise<boolean> {
  const response = await apiClient.post(`/messages/conversation/${conversationId}/read`);
  return response.data.data;
}

/** 会话免打扰开关，不影响服务端未读计数。 */
export async function setConversationMute(conversationId: number, mute: boolean): Promise<boolean> {
  const response = await apiClient.patch(`/messages/conversation/${conversationId}/mute`, { mute });
  return response.data.data;
}

/** 转发消息：targetUserId（好友）与 targetGroupId（群聊）二选一。 */
export async function forwardMessage(
  messageId: number,
  targetUserId?: number,
  targetGroupId?: number
): Promise<MessageDTO> {
  const response = await apiClient.post('/messages/forward', { messageId, targetUserId, targetGroupId });
  return response.data.data;
}

/** 全局搜索本人会话内的消息，按时间倒序。 */
export async function searchMessages(keyword: string, limit = 50): Promise<MessageDTO[]> {
  const response = await apiClient.get('/messages/search', { params: { keyword, limit } });
  return response.data.data || [];
}

/** 消息定位：以锚点消息为中心返回前后上下文窗口（正序）。 */
export async function getAroundMessages(
  conversationId: number,
  messageId: number,
  before = 10,
  after = 10
): Promise<MessageDTO[]> {
  const response = await apiClient.get(`/messages/conversation/${conversationId}/around`, {
    params: { messageId, before, after },
  });
  return response.data.data || [];
}

// ==================== 自定义表情包 ====================

export async function getStickers(): Promise<StickerDTO[]> {
  const response = await apiClient.get('/stickers');
  return response.data.data || [];
}

/** 收藏表情包：attachmentId 为本人上传的 kind=8 附件。 */
export async function addSticker(attachmentId: number): Promise<StickerDTO> {
  const response = await apiClient.post(`/stickers/${attachmentId}`);
  return response.data.data;
}

export async function removeSticker(stickerId: number): Promise<boolean> {
  const response = await apiClient.delete(`/stickers/${stickerId}`);
  return response.data.data;
}

/** 重排序：attachmentIds 按目标顺序。 */
export async function reorderStickers(attachmentIds: number[]): Promise<boolean> {
  const response = await apiClient.put('/stickers/order', attachmentIds);
  return response.data.data;
}

export async function sendMessage(
  receiverId: number,
  content: string,
  type = 'text',
  clientMsgId?: string,
  quoteMessageId?: number
): Promise<MessageDTO> {
  const response = await apiClient.post('/messages', {
    receiverId,
    content,
    type,
    clientMsgId,
    quoteMessageId,
  });
  return response.data.data;
}

/** 群聊发送：mentionUserIds 传被 @ 的用户ID，mentionAll 表示 @全体。 */
export async function sendGroupMessage(
  groupId: number,
  content: string,
  type = 'text',
  clientMsgId?: string,
  options?: { quoteMessageId?: number; mentionUserIds?: number[]; mentionAll?: boolean }
): Promise<MessageDTO> {
  const response = await apiClient.post('/messages', {
    groupId,
    content,
    type,
    clientMsgId,
    quoteMessageId: options?.quoteMessageId,
    mentionUserIds: options?.mentionUserIds,
    mentionAll: options?.mentionAll,
  });
  return response.data.data;
}

// ==================== 群聊 ====================

export async function createGroup(name: string, memberIds: number[]): Promise<GroupDTO> {
  const response = await apiClient.post('/groups', { name, memberIds });
  return response.data.data;
}

export async function getMyGroups(): Promise<GroupDTO[]> {
  const response = await apiClient.get('/groups/my');
  return response.data.data || [];
}

export async function getGroupMembers(groupId: number): Promise<GroupMemberDTO[]> {
  const response = await apiClient.get(`/groups/${groupId}/members`);
  return response.data.data || [];
}

export async function inviteGroupMembers(groupId: number, userIds: number[]): Promise<GroupDTO> {
  // 后端 InviteGroupRequest 字段为 memberIds，字段名必须对齐，否则 @NotEmpty 校验直接 400
  const response = await apiClient.post(`/groups/${groupId}/members`, { memberIds: userIds });
  return response.data.data;
}

export async function removeGroupMember(groupId: number, targetUserId: number): Promise<boolean> {
  const response = await apiClient.delete(`/groups/${groupId}/members/${targetUserId}`);
  return response.data.data;
}

export async function quitGroup(groupId: number): Promise<boolean> {
  const response = await apiClient.post(`/groups/${groupId}/quit`);
  return response.data.data;
}

export async function dismissGroup(groupId: number): Promise<boolean> {
  const response = await apiClient.delete(`/groups/${groupId}`);
  return response.data.data;
}

export async function updateGroupAnnouncement(groupId: number, announcement: string): Promise<GroupDTO> {
  const response = await apiClient.put(`/groups/${groupId}/announcement`, { announcement });
  return response.data.data;
}

/** 群主禁言/解禁成员。 */
export async function setGroupMemberMute(groupId: number, targetUserId: number, muted = true): Promise<boolean> {
  const response = await apiClient.patch(`/groups/${groupId}/members/${targetUserId}/mute`, { muted });
  return response.data.data;
}

/** 获取 IM WebSocket 一次性握手票据（30 秒有效、单次消费），避免长效 token 出现在 WS URL 中。 */
export async function getWsTicket(): Promise<string> {
  // Phase 2.3：票据签发已由 chat-svc 迁至 auth-svc，端点响应形状（{ticket}）保持一致
  const response = await apiClient.post('/auth/tickets/ws');
  return response.data.data.ticket;
}

/**
 * 上传附件：kind 缺省按扩展名自动分类（图片/文件）；
 * 7=语音条（mp3/wav/m4a/aac/ogg/webm ≤2MB）、8=自定义表情包（png/gif/webp ≤1MB）。
 */
export async function uploadAttachment(file: File, kind?: number): Promise<{
  id: number;
  originalName: string;
  mediaType: string;
  sizeBytes: number;
  kind: number;
}> {
  const body = new FormData();
  body.append('file', file);
  const response = await apiClient.post('/messages/attachments', body, {
    headers: { 'Content-Type': 'multipart/form-data' },
    params: kind ? { kind } : undefined,
    timeout: LONG_REQUEST_TIMEOUT_MS,
  });
  return response.data.data;
}

export async function downloadAttachment(id: number): Promise<Blob> {
  const response = await apiClient.get(`/messages/attachments/${id}`, { responseType: 'blob' });
  return response.data as Blob;
}

export async function recallMessage(messageId: number): Promise<MessageDTO> {
  const response = await apiClient.post(`/messages/${messageId}/recall`);
  return response.data.data;
}

export async function markMessageAsRead(messageId: number): Promise<boolean> {
  const response = await apiClient.patch(`/messages/${messageId}/read`);
  return response.data.data;
}

export async function markNotificationAsRead(notificationId: number): Promise<boolean> {
  const response = await apiClient.patch(`/messages/notifications/${notificationId}/read`);
  return response.data.data;
}

export async function markAsReadByFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.post('/messages/read-by-friend', null, {
    params: { friendId },
  });
  return response.data.data;
}

export async function getUnreadCount(): Promise<number> {
  const response = await apiClient.get('/messages/unread-count');
  return response.data.data;
}

export async function getSystemMessages(): Promise<MessageDTO[]> {
  const response = await apiClient.get('/messages/system');
  return response.data.data || [];
}