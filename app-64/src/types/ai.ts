/**
 * AI 会话域 DTO：会话概要与聊天消息。
 * 对应后端 AiConversation / AiChatMessage。
 */

/** AI 会话概要，对应 AiConversation */
export interface AiConversationSummary {
  id: number;
  userId: number;
  aiRobotId: number;
  conversationTitle?: string;
  lastMessageId?: number;
  lastMessageTime?: string;
  isTop?: boolean;
  isMute?: boolean;
  createTime?: string;
  updateTime?: string;
}

/** AI 聊天消息，对应 AiChatMessage */
export interface AiChatMessageEntry {
  id: number;
  conversationId: number;
  userId: number;
  aiRobotId: number;
  messageRole: number;
  messageType: number;
  messageContent: string;
  sendTime: string;
  isSuccess?: boolean;
  errorMsg?: string;
  createTime?: string;
}
