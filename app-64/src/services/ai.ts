/**
 * ai 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 */
import { apiClient, LONG_REQUEST_TIMEOUT_MS } from '@/db/client';
import type { PageResult } from '@/types/pagination';

export interface AiTrainingSummary {
  contextForPrompt: string;
  focusChars: string[];
  suggestedMode: string;
  recentAccuracy?: number;
  recentSpeed?: number;
  errorComparisonSummary?: string;
}

export async function getAiTrainingSummary(): Promise<AiTrainingSummary> {
  const response = await apiClient.get('/ai/training-summary');
  return response.data.data;
}

export interface AiChatResponse {
  reply: string;
  conversationId: number;
  messageId?: number;
}

export async function postAiChat(message: string, conversationId?: number): Promise<AiChatResponse> {
  // 同步对话需等待 LLM 返回，使用长超时，避免慢响应被默认 15s 提前中断
  const response = await apiClient.post('/ai/chat', { message, conversationId }, {
    timeout: LONG_REQUEST_TIMEOUT_MS,
  });
  return response.data.data;
}

/** AI 每日配额快照：limit<=0 表示不限制，remaining=-1；Redis 故障时返回零值。 */
export interface AiQuota {
  dailyMessageLimit: number;
  messagesUsed: number;
  remainingMessages: number;
  dailyCharLimit: number;
  charsUsed: number;
  remainingChars: number;
}

/** 拉取当前用户今日 AI 配额，用于展示每日额度与剩余量。 */
export async function getAiQuota(): Promise<AiQuota | null> {
  const response = await apiClient.get('/ai/quota');
  return response.data.data ?? null;
}

/** 会话列表条目（GET /ai/conversations，置顶优先、最近消息倒序）。 */
export interface AiConversationItem {
  conversationId: number;
  title: string;
  aiRobotId: number;
  lastMessageTime?: string;
  isTop: boolean;
}

/** 会话分页响应：page 从 1 起，total 为过滤后总数。 */
export interface AiConversationPage extends PageResult<AiConversationItem> {
  page: number;
  pageSize: number;
}

/** 拉取当前用户会话分页（AI 聊天应用左侧栏数据源）。 */
export async function listAiConversations(page = 1, pageSize = 50): Promise<AiConversationPage> {
  const response = await apiClient.get('/ai/conversations', { params: { page, pageSize } });
  return response.data.data;
}

/** 删除本人 AI 会话及全部历史消息；不存在或非本人返回 404。 */
export async function deleteAiConversation(conversationId: number): Promise<void> {
  await apiClient.delete(`/ai/conversations/${conversationId}`);
}

/** 历史消息条目：messageRole 1=用户 2=助手；success=false 为生成失败占位。 */
export interface AiChatMessageItem {
  messageId: number;
  messageRole: number;
  content: string;
  sendTime?: string;
  success?: boolean;
}

/** 消息分页响应：后端按最近消息倒序返回，前端展示前反转成正序时间流。 */
export interface AiChatMessagePage extends PageResult<AiChatMessageItem> {
  page: number;
  pageSize: number;
}

/** 拉取会话历史消息分页；会话不存在或不属于当前用户时后端返回 404。 */
export async function listAiConversationMessages(
  conversationId: number,
  page = 1,
  pageSize = 50
): Promise<AiChatMessagePage> {
  const response = await apiClient.get(`/ai/conversations/${conversationId}/messages`, {
    params: { page, pageSize },
  });
  return response.data.data;
}