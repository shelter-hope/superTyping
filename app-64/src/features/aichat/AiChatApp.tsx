/**
 * aichat 应用编排组件：左侧会话列表 + 右侧聊天面板。
 * 职责边界：只做 hook 接线与窄屏单栏切换；会话拉取、历史消息、发送编排都在同目录 hook。
 */
import { useState } from 'react';
import { SessionList } from './SessionList';
import { ChatPanel } from './ChatPanel';
import { useAiChatSessions } from './useAiChatSessions';
import { useConversationMessages } from './useConversationMessages';

/** 未选中任何会话时的标题：该状态下发送会创建新会话 */
const NEW_SESSION_TITLE = '新会话';

export function AiChatApp() {
  const {
    sessions,
    loading,
    error,
    refresh,
    activeId,
    setActiveId,
    upsertNewSession,
    deleteSession,
    deletingId,
  } = useAiChatSessions();
  const {
    messages,
    loading: messagesLoading,
    loadError,
    sending,
    sendError,
    send,
    reload,
  } = useConversationMessages(activeId, upsertNewSession);

  // 窄屏（<md）单栏切换；宽屏两栏并存，此状态不生效
  const [mobileView, setMobileView] = useState<'list' | 'chat'>('list');

  const activeSession = sessions.find((session) => session.conversationId === activeId);
  const title = activeSession?.title || NEW_SESSION_TITLE;

  const handleSelect = (conversationId: number) => {
    setActiveId(conversationId);
    setMobileView('chat');
  };

  const handleNew = () => {
    setActiveId(null);
    setMobileView('chat');
  };

  // 删除不可恢复，先二次确认；失败保留原列表并提示，由用户重试
  const handleDelete = (conversationId: number) => {
    if (!window.confirm('删除该会话及其全部消息？此操作不可恢复。')) return;
    void deleteSession(conversationId).catch(() => {
      window.alert('删除失败，请稍后重试');
    });
  };

  return (
    <div className="flex h-[calc(100vh-14rem)] max-h-[720px] min-h-[480px] border border-border">
      <div className={mobileView === 'list' ? 'flex min-h-0 w-full md:w-64' : 'hidden min-h-0 md:flex md:w-64'}>
        <SessionList
          sessions={sessions}
          activeId={activeId}
          loading={loading}
          error={error}
          onSelect={handleSelect}
          onNew={handleNew}
          onRetry={() => void refresh()}
          onDelete={handleDelete}
          deletingId={deletingId}
        />
      </div>
      <div className={mobileView === 'chat' ? 'flex min-h-0 flex-1' : 'hidden min-h-0 flex-1 md:flex'}>
        <ChatPanel
          title={title}
          messages={messages}
          loading={messagesLoading}
          loadError={loadError}
          sending={sending}
          sendError={sendError}
          onSend={(text) => void send(text)}
          onRetryLoad={reload}
          onBack={() => setMobileView('list')}
        />
      </div>
    </div>
  );
}
