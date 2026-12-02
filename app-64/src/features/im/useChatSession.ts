import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '@/hooks/use-toast';
import { useImSocket } from '@/hooks/use-im-socket';
import { imSocket, type ImEvent, type ImStatus } from '@/services/imSocket';
import type { GroupDTO, GroupMemberDTO, MessageDTO, Profile } from '@/types/database';
import {
  getMessagesByFriend,
  getConversationMessagesBefore,
  getAroundMessages,
  getConversations,
  markAsReadByFriend,
  markConversationRead,
  sendMessage,
  sendGroupMessage,
  uploadAttachment,
  recallMessage,
  getMyGroups,
  getGroupMembers,
} from '@/services/social';
import { getProfile } from '@/services/user';
import { IM_EVENT } from './contracts';
import { mergeMessages, previewText } from './messageMerge';
import { parseMentions } from './mentions';

const POLL_INTERVAL_MS = 3000;

/**
 * 会话编排 hook：单聊（friendId>0）与群聊（groupId>0）二选一双形态。
 * 群消息按 groupId 匹配推送，单聊仍按收发双方匹配。
 * 会话级接口（历史/已读/定位）按会话行主键（UserConversation.id）调用：
 * 初始化时从会话列表解析，搜索直进等行未就绪场景再懒解析。
 */
export function useChatSession(
  user: { userId: number; username?: string } | null,
  friendId: number,
  groupId = 0
) {
  const { toast } = useToast();
  const isGroup = groupId > 0;
  const [friend, setFriend] = useState<Profile | null>(null);
  const [group, setGroup] = useState<GroupDTO | null>(null);
  const [members, setMembers] = useState<GroupMemberDTO[]>([]);
  const [messages, setMessages] = useState<MessageDTO[]>([]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [friendTyping, setFriendTyping] = useState(false);
  // 引用回复目标：仅保留已落库消息（负 id 乐观消息不可引用）
  const [quoteTarget, setQuoteTarget] = useState<MessageDTO | null>(null);
  const typingSent = useRef(false);
  const typingStop = useRef<number | undefined>(undefined);
  const typingHide = useRef<number | undefined>(undefined);
  // 递减负数临时 id：保证本地唯一（负数不会与服务端 id 冲突），ACK 后由 clientMsgId 对账替换
  const tempId = useRef(-1);
  // 会话行主键（UserConversation.id）：before/read/around 接口均按行主键定位；
  // 群会话 target_user_id 的 -groupId 只是行内编码，不能当主键传给这些接口
  const convRowIdRef = useRef(0);

  const handleImEvent = useCallback(
    (event: ImEvent) => {
      if (!user || (!friendId && !groupId)) return;
      if (event.type === IM_EVENT.MESSAGE) {
        const m = event.message;
        // 单聊：收发双方精确匹配；群聊：groupId 命中即可（成员发言都归属本群）
        const inConversation = isGroup
          ? m.groupId === groupId
          : (m.senderId === friendId && m.receiverId === user.userId) ||
            (m.senderId === user.userId && m.receiverId === friendId);
        if (!inConversation) return;
        setMessages((prev) => mergeMessages(prev, [m]));
        // 打开中的会话即时清除未读：群聊来自他人、单聊来自对方
        if (isGroup && m.senderId !== user.userId && convRowIdRef.current > 0) {
          markConversationRead(convRowIdRef.current).catch((e) => console.error('标记已读失败:', e));
        } else if (!isGroup && m.senderId === friendId) {
          markAsReadByFriend(friendId).catch((e) => console.error('标记已读失败:', e));
        }
      } else if (event.type === IM_EVENT.ACK) {
        setMessages((prev) =>
          prev.map((m) =>
            m.clientMsgId === event.clientMsgId ? { ...m, id: event.id, serverSeq: event.serverSeq } : m
          )
        );
      } else if (event.type === IM_EVENT.READ && !isGroup && event.readerId === friendId) {
        setMessages((prev) =>
          prev.map((m) => (m.senderId === user.userId && !m.isRead ? { ...m, isRead: true } : m))
        );
      } else if (event.type === IM_EVENT.RECALL) {
        setMessages((prev) =>
          prev.map((m) =>
            m.clientMsgId === event.clientMsgId ? { ...m, recalled: true, content: '' } : m
          )
        );
      } else if (event.type === IM_EVENT.TYPING && !isGroup && event.userId === friendId) {
        setFriendTyping(event.typing);
        window.clearTimeout(typingHide.current);
        if (event.typing) {
          typingHide.current = window.setTimeout(() => setFriendTyping(false), 3000);
        }
      } else if (event.type === IM_EVENT.ERROR) {
        toast({ title: '发送失败', description: event.message, variant: 'destructive' });
        if (event.clientMsgId) {
          setMessages((prev) => prev.filter((m) => m.clientMsgId !== event.clientMsgId || m.id > 0));
        }
      }
    },
    [user, friendId, groupId, isGroup, toast]
  );

  const imStatus = useImSocket(handleImEvent, !!user);

  const loadMessages = useCallback(async (rowId?: number) => {
    if (!user) return;
    try {
      // beforeId 缺省 = 拉最新一页；保留本地乐观消息（负 id）等待 ACK 对账。
      // 群会话行尚未解析（新建群还没有会话行）时跳过，首条发言后行随消息产生
      const cid = rowId ?? convRowIdRef.current;
      const msgs = isGroup
        ? cid > 0
          ? await getConversationMessagesBefore(cid)
          : []
        : await getMessagesByFriend(friendId, 0);
      setMessages((prev) => mergeMessages(prev.filter((m) => m.id < 0), msgs));
    } catch (error) {
      console.error('Failed to load messages', error);
    }
  }, [user, isGroup, friendId]);

  // 单聊初始化：拉对方资料 + 清未读 + 历史
  useEffect(() => {
    if (!user || isGroup || !friendId) return;
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const data = await getProfile(friendId);
        if (!cancelled) setFriend(data);
        await markAsReadByFriend(friendId);
        await loadMessages();
      } catch (error) {
        console.error('加载数据失败:', error);
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [user, isGroup, friendId, loadMessages]);

  // 群聊初始化：群信息 + 成员名单 + 会话行主键解析 + 清未读 + 历史
  useEffect(() => {
    if (!user || !isGroup) return;
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const [groups, memberList, convs] = await Promise.all([
          getMyGroups(),
          getGroupMembers(groupId),
          getConversations(),
        ]);
        if (cancelled) return;
        setGroup(groups.find((g) => g.id === groupId) ?? null);
        setMembers(memberList);
        const row = convs.find((c) => c.conversationType === 2 && c.groupId === groupId);
        convRowIdRef.current = row?.conversationId ?? 0;
        if (convRowIdRef.current > 0) await markConversationRead(convRowIdRef.current);
        await loadMessages();
      } catch (error) {
        console.error('加载数据失败:', error);
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [user, isGroup, groupId, loadMessages]);

  // WS 断开时降级轮询；重连成功立即刷新一次。用前值比较避免首屏与初始化 effect 重复拉历史（F-11）
  const prevImStatusRef = useRef<ImStatus>(imStatus);
  useEffect(() => {
    if (!user || (!friendId && !groupId)) return;
    const wasOpen = prevImStatusRef.current === 'open';
    prevImStatusRef.current = imStatus;
    if (imStatus === 'open') {
      if (!wasOpen) loadMessages();
      return;
    }
    const interval = setInterval(loadMessages, POLL_INTERVAL_MS);
    return () => clearInterval(interval);
  }, [user, friendId, groupId, imStatus, loadMessages]);

  function notifyTyping(value: string) {
    // 输入状态仅单聊支持（后端 typing 帧按 receiverId 定向扇出）
    if (isGroup || imStatus !== 'open' || !friendId) return;
    if (!value) {
      if (typingSent.current) {
        imSocket.send({ action: 'typing', receiverId: friendId, typing: false });
        typingSent.current = false;
      }
      window.clearTimeout(typingStop.current);
      return;
    }
    if (!typingSent.current) {
      imSocket.send({ action: 'typing', receiverId: friendId, typing: true });
      typingSent.current = true;
    }
    window.clearTimeout(typingStop.current);
    typingStop.current = window.setTimeout(() => {
      imSocket.send({ action: 'typing', receiverId: friendId, typing: false });
      typingSent.current = false;
    }, 2000);
  }

  async function deliver(
    content: string,
    type: string,
    extra: Partial<MessageDTO> = {},
    sendOptions?: { quoteMessageId?: number; mentionUserIds?: number[]; mentionAll?: boolean }
  ) {
    if (!user) return;
    const clientMsgId = crypto.randomUUID();
    const optimistic: MessageDTO = {
      id: tempId.current--,
      senderId: user.userId,
      senderName: user.username || '我',
      receiverId: isGroup ? 0 : friendId,
      groupId: isGroup ? groupId : undefined,
      content,
      sendTime: new Date().toISOString(),
      isRead: false,
      type,
      clientMsgId,
      ...extra,
    };
    setMessages((prev) => mergeMessages(prev, [optimistic]));
    // WS chat 帧：群聊带 groupId（成员校验/禁言在服务端），单聊带 receiverId；
    // quote/mention 字段缺省时 JSON.stringify 自动剔除
    const sentOnSocket =
      imStatus === 'open' &&
      imSocket.send({
        action: 'chat',
        ...(isGroup ? { groupId } : { receiverId: friendId }),
        content,
        type,
        clientMsgId,
        quoteMessageId: sendOptions?.quoteMessageId,
        mentionUserIds: sendOptions?.mentionUserIds?.length ? sendOptions.mentionUserIds : undefined,
        mentionAll: sendOptions?.mentionAll || undefined,
      });
    if (sentOnSocket) return;
    try {
      const saved = isGroup
        ? await sendGroupMessage(groupId, content, type, clientMsgId, sendOptions)
        : await sendMessage(friendId, content, type, clientMsgId, sendOptions?.quoteMessageId);
      setMessages((prev) => mergeMessages(prev, [saved]));
    } catch (error) {
      setMessages((prev) => prev.filter((m) => m.clientMsgId !== clientMsgId));
      throw error;
    }
  }

  async function handleSend() {
    if (!input.trim() || sending) return;
    const content = input.trim();
    setInput('');
    notifyTyping('');
    setSending(true);
    try {
      // 群聊解析 @提及（@全体成员仅群主生效，由服务端校验）；引用随文本一并发送
      const mentions = isGroup ? parseMentions(content, members) : { userIds: [] as number[], all: false };
      const quoteMessageId = quoteTarget && quoteTarget.id > 0 ? quoteTarget.id : undefined;
      // 乐观消息带上引用快照：本地气泡立即可见，ACK 后由服务端行同样携带
      const quotePreview = quoteTarget ? previewText(quoteTarget) : undefined;
      await deliver(content, 'text', quotePreview ? { quoteMessageId, quotePreview } : {}, {
        quoteMessageId,
        mentionUserIds: mentions.userIds.length ? mentions.userIds : undefined,
        mentionAll: mentions.all || undefined,
      });
      setQuoteTarget(null);
    } catch (error) {
      console.error('发送消息失败:', error);
      toast({ title: '发送失败', description: '无法发送消息', variant: 'destructive' });
      setInput(content);
    } finally {
      setSending(false);
    }
  }

  async function handleSticker(content: string, type = 'emoji') {
    setSending(true);
    try {
      await deliver(content, type);
    } catch (error) {
      toast({
        title: '发送失败',
        description: error instanceof Error ? error.message : '无法发送表情',
        variant: 'destructive',
      });
    } finally {
      setSending(false);
    }
  }

  async function handleFile(file: File) {
    setSending(true);
    try {
      const uploaded = await uploadAttachment(file);
      const type = uploaded.kind === 5 ? 'image' : 'file';
      await deliver(String(uploaded.id), type, {
        attachmentName: uploaded.originalName,
        attachmentMediaType: uploaded.mediaType,
        attachmentSize: uploaded.sizeBytes,
      });
    } catch (error) {
      toast({
        title: '上传失败',
        description: error instanceof Error ? error.message : '无法发送文件',
        variant: 'destructive',
      });
    } finally {
      setSending(false);
    }
  }

  /** 语音条：kind=7 附件上传后按 voice 类型投递。 */
  async function handleVoice(file: File) {
    setSending(true);
    try {
      const uploaded = await uploadAttachment(file, 7);
      await deliver(String(uploaded.id), 'voice', {
        attachmentMediaType: uploaded.mediaType,
        attachmentSize: uploaded.sizeBytes,
      });
    } catch (error) {
      toast({
        title: '发送失败',
        description: error instanceof Error ? error.message : '语音发送失败',
        variant: 'destructive',
      });
    } finally {
      setSending(false);
    }
  }

  /** 搜索定位：以锚点消息为中心拉取上下文窗口合并进消息流，返回是否成功定位。 */
  async function jumpToMessage(messageId: number): Promise<boolean> {
    if (!user || (!isGroup && !friendId)) return false;
    try {
      let cid = convRowIdRef.current;
      if (cid <= 0) {
        // 会话行未就绪（如从搜索结果直接进入会话）：从会话列表懒解析主键
        const convs = await getConversations();
        const row = isGroup
          ? convs.find((c) => c.conversationType === 2 && c.groupId === groupId)
          : convs.find((c) => c.conversationType === 1 && c.senderId === friendId);
        cid = row?.conversationId ?? 0;
        convRowIdRef.current = cid;
      }
      if (cid <= 0) return false;
      const rows = await getAroundMessages(cid, messageId);
      setMessages((prev) => mergeMessages(prev.filter((m) => m.id < 0), rows));
      return true;
    } catch (error) {
      console.error('定位消息失败:', error);
      return false;
    }
  }

  /** 群管理变更后的刷新：群信息 + 成员名单 + 会话行重新解析。 */
  async function reloadGroup() {
    if (!isGroup) return;
    try {
      const [groups, memberList, convs] = await Promise.all([
        getMyGroups(),
        getGroupMembers(groupId),
        getConversations(),
      ]);
      setGroup(groups.find((g) => g.id === groupId) ?? null);
      setMembers(memberList);
      const row = convs.find((c) => c.conversationType === 2 && c.groupId === groupId);
      convRowIdRef.current = row?.conversationId ?? 0;
    } catch (error) {
      console.error('刷新群信息失败:', error);
    }
  }

  async function handleRecall(message: MessageDTO) {
    try {
      await recallMessage(message.id);
      setMessages((prev) =>
        prev.map((item) =>
          item.id === message.id || (message.clientMsgId && item.clientMsgId === message.clientMsgId)
            ? { ...item, recalled: true, content: '' }
            : item
        )
      );
    } catch (error) {
      toast({
        title: '撤回失败',
        description: error instanceof Error ? error.message : '无法撤回',
        variant: 'destructive',
      });
    }
  }

  return {
    friend,
    group,
    members,
    isGroup,
    messages,
    input,
    setInput,
    loading,
    sending,
    friendTyping,
    imStatus: imStatus as ImStatus,
    notifyTyping,
    handleSend,
    handleSticker,
    handleVoice,
    handleFile,
    handleRecall,
    quoteTarget,
    setQuoteTarget,
    jumpToMessage,
    reloadGroup,
    toast,
  };
}
