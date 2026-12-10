/**
 * aichat 教练模式外壳：单会话、无历史列表，清空即开新会话。
 * 职责边界：复用同目录 useConversationMessages 与 ChatPanel，只维护本地 conversationId；
 * 与 AiChatApp 的差别仅在「不展示会话列表、清空后重新开始」。
 */
import { useState } from 'react';
import { useToast } from '@/hooks/use-toast';
import { ChatPanel } from './ChatPanel';
import { useConversationMessages } from './useConversationMessages';

const COACH_TITLE = 'AI 助手';
const COACH_DESCRIPTION = '通过后端配置的模型回答，能读到你的历史记录';

export function CoachChat() {
  const { toast } = useToast();
  // 教练页不加载历史会话：首条消息创建新会话，清空则回到未落库状态
  const [conversationId, setConversationId] = useState<number | null>(null);
  const { messages, loading, loadError, sending, sendError, send, reload } = useConversationMessages(
    conversationId,
    (session) => setConversationId(session.conversationId)
  );

  const handleClear = () => {
    setConversationId(null);
    toast({ title: '已清空', description: '可重新开始对话（将使用新的会话）' });
  };

  return (
    <div className="flex h-[calc(100vh-16rem)] max-h-[680px] min-h-[420px] border border-border">
      <ChatPanel
        title={COACH_TITLE}
        description={COACH_DESCRIPTION}
        messages={messages}
        loading={loading}
        loadError={loadError}
        sending={sending}
        sendError={sendError}
        onSend={(text) => void send(text)}
        onRetryLoad={reload}
        onClear={handleClear}
      />
    </div>
  );
}
