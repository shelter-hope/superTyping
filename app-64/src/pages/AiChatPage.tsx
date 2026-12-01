// AI 聊天页面：仅做登录态守卫与页面骨架，会话/消息编排在 features/aichat
import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { AiChatApp } from '@/features/aichat/AiChatApp';

export default function AiChatPage() {
  const { user } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    if (!user) {
      navigate('/login');
    }
  }, [user, navigate]);

  if (!user) {
    return (
      <div className="container flex min-h-[calc(100vh-4rem)] items-center justify-center">
        <span className="label-mono text-muted-foreground">载入 · LOADING</span>
      </div>
    );
  }

  return (
    <PageBody>
      <PageHeader
        eyebrow="聊天 · AICHAT"
        title="聊过的都留在这里"
        description="左侧是历史会话，右侧继续对话。模型读得到你的训练记录，回答会结合你的实际数据。"
      />
      <div className="mt-8">
        <AiChatApp />
      </div>
    </PageBody>
  );
}
