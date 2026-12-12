import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api, LONG_REQUEST_TIMEOUT_MS: 60000 }));

import {
  deleteAiConversation,
  getAiQuota,
  getAiTrainingSummary,
  listAiConversationMessages,
  listAiConversations,
  postAiChat,
} from './ai';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/ai 训练摘要', () => {
  it('直接透传后端 data', async () => {
    const summary = {
      contextForPrompt: '最近偏慢',
      focusChars: ['的', '了'],
      suggestedMode: 'endless',
      recentAccuracy: 0.9,
    };
    api.get.mockResolvedValueOnce({ data: { data: summary } });

    expect(await getAiTrainingSummary()).toEqual(summary);
    expect(api.get).toHaveBeenCalledWith('/ai/training-summary');
  });
});

describe('services/ai 对话', () => {
  it('同步对话使用长超时并透传可选会话 id', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { reply: '你好', conversationId: 3 } } });

    expect(await postAiChat('你好', 3)).toEqual({ reply: '你好', conversationId: 3 });
    expect(api.post).toHaveBeenCalledWith(
      '/ai/chat',
      { message: '你好', conversationId: 3 },
      { timeout: 60000 }
    );
  });

  it('未指定会话时 conversationId 为 undefined', async () => {
    await postAiChat('新对话');

    expect(api.post).toHaveBeenLastCalledWith(
      '/ai/chat',
      { message: '新对话', conversationId: undefined },
      { timeout: 60000 }
    );
  });
});

describe('services/ai 配额', () => {
  it('无数据时返回 null', async () => {
    expect(await getAiQuota()).toBeNull();
    expect(api.get).toHaveBeenCalledWith('/ai/quota');
  });

  it('返回配额快照', async () => {
    const quota = { dailyMessageLimit: 50, messagesUsed: 0, remainingMessages: 50 };
    api.get.mockResolvedValueOnce({ data: { data: quota } });

    expect(await getAiQuota()).toEqual(quota);
  });
});

describe('services/ai 会话', () => {
  it('会话分页默认 page=1/pageSize=50', async () => {
    const page = { content: [], total: 0, page: 1, pageSize: 50 };
    api.get.mockResolvedValueOnce({ data: { data: page } });

    expect(await listAiConversations()).toEqual(page);
    expect(api.get).toHaveBeenCalledWith('/ai/conversations', { params: { page: 1, pageSize: 50 } });
  });

  it('会话分页支持自定义分页', async () => {
    await listAiConversations(2, 10);

    expect(api.get).toHaveBeenLastCalledWith('/ai/conversations', { params: { page: 2, pageSize: 10 } });
  });

  it('删除会话不带返回体', async () => {
    await deleteAiConversation(7);

    expect(api.delete).toHaveBeenCalledWith('/ai/conversations/7');
  });

  it('历史消息默认分页并拼接会话路径', async () => {
    const page = { content: [], total: 0, page: 1, pageSize: 50 };
    api.get.mockResolvedValueOnce({ data: { data: page } });

    expect(await listAiConversationMessages(5)).toEqual(page);
    expect(api.get).toHaveBeenCalledWith('/ai/conversations/5/messages', {
      params: { page: 1, pageSize: 50 },
    });
  });

  it('历史消息支持自定义分页', async () => {
    await listAiConversationMessages(5, 3, 20);

    expect(api.get).toHaveBeenLastCalledWith('/ai/conversations/5/messages', {
      params: { page: 3, pageSize: 20 },
    });
  });
});
