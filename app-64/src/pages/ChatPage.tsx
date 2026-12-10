/**
 * 聊天页面壳：只解析路由参数并渲染 features/im/ChatThread。
 * 会话编排、消息流与写信栏均在 features/im 内，页面不持有业务状态。
 */
import { useParams } from 'react-router-dom';
import { ChatThread } from '@/features/im/ChatThread';

export default function ChatPage() {
  const { friendId, groupId } = useParams<{ friendId?: string; groupId?: string }>();
  const fId = friendId ? parseInt(friendId, 10) : 0;
  const gId = groupId ? parseInt(groupId, 10) : 0;
  return <ChatThread friendId={Number.isNaN(fId) ? 0 : fId} groupId={Number.isNaN(gId) ? 0 : gId} />;
}
