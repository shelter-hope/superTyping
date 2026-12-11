/**
 * 好友与即时通讯域 DTO：好友、好友请求、消息、群组、表情包。
 * 对应后端 FriendResponseDTO / FriendRequestDTO / MessageDTO / GroupDTO / GroupMemberDTO / StickerDTO。
 */

/** 好友信息，对应后端 FriendResponseDTO */
export interface FriendResponseDTO {
  id: number;
  userId: number;
  username: string;
  avatar?: string;
  bio?: string;
  isOnline?: boolean;
  lastActiveTime?: string;
}

/** 好友请求，对应后端 FriendRequestDTO */
export interface FriendRequestDTO {
  id: number;
  senderId: number;
  senderName: string;
  receiverId: number;
  receiverName: string;
  sendTime: string;
  status: string;
  applyMessage?: string;
}

/** 消息，对应后端 MessageDTO */
export interface MessageDTO {
  id: number;
  senderId: number;
  senderName: string;
  senderAvatar?: string;
  receiverId: number;
  receiverName?: string;
  content: string;
  sendTime: string;
  isRead: boolean;
  type: string;
  /** 系统通知子类型：1-好友申请 2-系统公告 3-游戏奖励 4-任务提醒 5-异常通知；非通知消息为空 */
  notificationType?: number | null;
  conversationId?: number;
  unreadCount?: number;
  clientMsgId?: string;
  serverSeq?: number;
  recalled?: boolean;
  attachmentName?: string;
  attachmentMediaType?: string;
  attachmentSize?: number;
  /** 会话类型 1-单聊 2-群聊；群聊行 receiverId 为 0 哨兵 */
  conversationType?: 1 | 2;
  /** 群聊消息所属群ID，单聊为空 */
  groupId?: number | null;
  /** 群名称（会话列表行返回，消息行可能为空） */
  groupName?: string | null;
  /** 引用回复目标消息ID */
  quoteMessageId?: number | null;
  /** 引用内容快照（引用时刻文本，不随后续撤回联动） */
  quotePreview?: string | null;
  /** 被 @ 名单：逗号分隔用户ID字符串，含 "all" 表示 @全体；后端原样返回 */
  mentionUserIds?: string | null;
  /** 会话行字段：是否有 @我 未读 */
  hasMention?: boolean;
  /** 会话行字段：免打扰 */
  isMute?: boolean;
}

/** 群信息，对应后端 GroupDTO（JSON 字段为 id） */
export interface GroupDTO {
  id: number;
  name: string;
  ownerId: number;
  announcement?: string | null;
  memberCount: number;
  createTime?: string;
}

/** 群成员，对应后端 GroupMemberDTO */
export interface GroupMemberDTO {
  userId: number;
  username?: string;
  nickname?: string | null;
  avatar?: string;
  /** 1-群主 2-成员 */
  role: number;
  /** 是否被群主禁言 */
  muted: boolean;
  joinTime?: string;
}

/** 用户自定义表情包，对应后端 StickerDTO；图片经 /messages/attachments/{attachmentId} 获取 */
export interface StickerDTO {
  id: number;
  attachmentId: number;
  sortOrder: number;
}

export type Friend = FriendResponseDTO;

/** 好友关系概要，对应 FriendRelation */
export interface FriendRelationEntry {
  id: number;
  userId: number;
  friendUserId: number;
  relationStatus: number;
  applyTime: string;
  agreeTime?: string;
  createTime?: string;
  updateTime?: string;
}

/** 好友聊天消息概要，对应 FriendChatMessage */
export interface FriendChatMessageEntry {
  id: number;
  conversationId: number;
  senderId: number;
  receiverId: number;
  messageType: number;
  messageContent: string;
  sendTime: string;
  readStatus: number;
  readTime?: string;
  isRecall: boolean;
  recallTime?: string;
  createTime?: string;
}
