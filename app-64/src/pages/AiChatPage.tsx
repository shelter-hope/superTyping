// AI 聊天页面：仅做登录态守卫与页面骨架，会话/消息编排在 features/aichat
import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { AiChatApp } from '@/features/aichat/AiChatApp';
import { getAiQuota, type AiQuota } from '@/services/ai';

export default function AiChatPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [quota, setQuota] = useState<AiQuota | null>(null);

  useEffect(() => {
    if (!user) {
      navigate('/login');
    }
  }, [user, navigate]);

  useEffect(() => {
    if (!user) return;
    getAiQuota()
      .then(setQuota)
      .catch((error) => console.warn('加载 AI 配额失败:', error));
  }, [user]);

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
        description="左侧是历史会话，右侧继续对话。模型会读取你最近 20 局的训练记录作为上下文，回答会结合你的实际数据。"
      />
      <div className="mt-8">
        {quota && (quota.dailyMessageLimit > 0 || quota.dailyCharLimit > 0) ? (
          <p className="mb-3 label-mono text-[12px] text-muted-foreground">
            今日剩余{' '}
            {quota.dailyMessageLimit > 0
              ? `${Math.max(0, quota.remainingMessages)} / ${quota.dailyMessageLimit} 次`
              : '不限次数'}
            {quota.dailyCharLimit > 0
              ? ` · ${Math.max(0, quota.remainingChars)} / ${quota.dailyCharLimit} 字符`
              : ''}
          </p>
        ) : null}
        <AiChatApp />
      </div>
    </PageBody>
  );
}
