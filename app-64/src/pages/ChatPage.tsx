/**
 * 聊天页面壳：会话列表 + 聊天线程的双栏布局，窄屏把会话列表折叠为抽屉。
 * 业务编排仍在 features/im（ChatSidebar / ChatThread），本页只解析路由参数与抽屉开关。
 */
import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { MessagesSquare } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { ChatSidebar } from '@/features/im/ChatSidebar';
import { ChatThread } from '@/features/im/ChatThread';

export default function ChatPage() {
  const { friendId, groupId } = useParams<{ friendId?: string; groupId?: string }>();
  const parsedFriendId = friendId ? parseInt(friendId, 10) : 0;
  const parsedGroupId = groupId ? parseInt(groupId, 10) : 0;
  const friend = Number.isNaN(parsedFriendId) ? 0 : parsedFriendId;
  const group = Number.isNaN(parsedGroupId) ? 0 : parsedGroupId;
  const [listOpen, setListOpen] = useState(false);

  return (
    <div className="container max-w-7xl py-4 sm:py-6">
      <div className="grid gap-4 md:grid-cols-[280px_minmax(0,1fr)]">
        <aside className="hidden min-h-0 md:block">
          <div className="sticky top-20 h-[calc(100dvh-7rem)]">
            <ChatSidebar activeFriendId={friend} activeGroupId={group} />
          </div>
        </aside>

        <div className="min-w-0">
          <Button
            variant="outline"
            size="sm"
            className="mb-3 md:hidden"
            onClick={() => setListOpen(true)}
          >
            <MessagesSquare className="h-4 w-4" />
            会话
          </Button>
          <ChatThread embedded friendId={friend} groupId={group} />
        </div>
      </div>

      {listOpen && (
        <div className="fixed inset-0 z-50 bg-background p-3 md:hidden">
          <div className="mb-2 flex justify-end">
            <Button variant="ghost" size="sm" onClick={() => setListOpen(false)}>
              关闭
            </Button>
          </div>
          <div className="h-[calc(100dvh-5.5rem)]">
            <ChatSidebar
              activeFriendId={friend}
              activeGroupId={group}
              onNavigate={() => setListOpen(false)}
            />
          </div>
        </div>
      )}
    </div>
  );
}
