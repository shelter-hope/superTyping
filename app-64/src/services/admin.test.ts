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

vi.mock('@/db/client', () => ({ apiClient: api }));

import {
  adminClearGameRuleGray,
  adminCreateApiKey,
  adminCreateSystemDictionary,
  adminCreateSystemWord,
  adminDeleteGameRecord,
  adminDeleteNotification,
  adminDeleteSystemDictionary,
  adminDeleteSystemWord,
  adminDeleteUserGameData,
  adminExportSystemDictionary,
  adminGetAdaptLogsTrend,
  adminGetAiChatMessages,
  adminGetAiConversations,
  adminGetAiUsage,
  adminGetApiKeyUsage,
  adminGetApiKeys,
  adminGetCharacterStats,
  adminGetCustomDictionaries,
  adminGetCustomDictionaryWords,
  adminGetFriendChatMessages,
  adminGetFriendRelations,
  adminGetGameRecords,
  adminGetGameRule,
  adminGetGameRuleVersions,
  adminGetKeyConfusion,
  adminGetLeaderboardEntries,
  adminGetMonsterData,
  adminGetOperationLogs,
  adminGetOverview,
  adminGetRules,
  adminGetStringParents,
  adminGetSystemDictionaries,
  adminGetSystemDictionaryWords,
  adminGetSystemMonsterCommonConfigs,
  adminGetSystemMonsterTypeConfigs,
  adminGetSystemNotifications,
  adminGetSystemParams,
  adminGetUserAppConfigs,
  adminGetUserConversations,
  adminGetUserDailyStats,
  adminGetUserGameModeConfigs,
  adminGetUserInfoSnapshots,
  adminGetUserModelAdaptLogs,
  adminGetUserModelParams,
  adminGetUserMonsterConfigs,
  adminGetUsers,
  adminImportSystemDictionary,
  adminPatchModelConstant,
  adminPatchModelInitParam,
  adminPatchMonsterCommonConfig,
  adminPatchMonsterTypeConfig,
  adminPublishGameRule,
  adminPublishNotification,
  adminRevokeApiKey,
  adminRollbackGameRule,
  adminSaveGameRuleDraft,
  adminSetCustomDictionaryVisibility,
  adminSetGameRuleGray,
  adminSetSystemDictionaryActive,
  adminSimulateGameRule,
  adminUpdateGameRecord,
  adminUpdateSystemDictionary,
  adminUpdateUserProfile,
  adminUpdateUserRole,
  adminUpdateUserStatus,
  getMonsterConfigs,
  updateMonsterConfig,
} from './admin';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.put.mockResolvedValue({ data: { data: undefined } });
  api.patch.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/admin API Key', () => {
  it('查询密钥透传分页参数', async () => {
    await adminGetApiKeys({ userId: 1, page: 2, pageSize: 20 });
    expect(api.get).toHaveBeenCalledWith('/admin/api-keys', {
      params: { userId: 1, page: 2, pageSize: 20 },
    });
  });

  it('签发与吊销密钥', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1, plainKey: 'k' } } });
    api.delete.mockResolvedValueOnce({ data: { data: true } });

    expect(await adminCreateApiKey({ userId: 1, name: 'n' })).toEqual({ id: 1, plainKey: 'k' });
    expect(api.post).toHaveBeenCalledWith('/admin/api-keys', { userId: 1, name: 'n' });
    expect(await adminRevokeApiKey(1)).toBe(true);
    expect(api.delete).toHaveBeenCalledWith('/admin/api-keys/1');
  });

  it('调用量默认近 7 天', async () => {
    await adminGetApiKeyUsage(1);
    expect(api.get).toHaveBeenCalledWith('/admin/api-keys/1/usage', { params: { days: 7 } });

    await adminGetApiKeyUsage(1, 30);
    expect(api.get).toHaveBeenLastCalledWith('/admin/api-keys/1/usage', { params: { days: 30 } });
  });
});

describe('services/admin 系统与词库', () => {
  it('系统参数、系统词库与自定义词库列表透传参数', async () => {
    await adminGetSystemParams({ page: 1, pageSize: 10, paramName: 'p' });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/system-params', {
      params: { page: 1, pageSize: 10, paramName: 'p' },
    });

    await adminGetSystemDictionaries({ name: 'n', category: 'c', isActive: true });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/system-dictionaries', {
      params: { name: 'n', category: 'c', isActive: true },
    });

    await adminGetCustomDictionaries({ userId: 1, isPublic: false });
    expect(api.get).toHaveBeenNthCalledWith(3, '/admin/custom-dictionaries', {
      params: { userId: 1, isPublic: false },
    });
  });

  it('词条分页默认 page=1/pageSize=50', async () => {
    await adminGetSystemDictionaryWords(3);
    expect(api.get).toHaveBeenLastCalledWith('/admin/system-dictionary-words', {
      params: { dictId: 3, page: 1, pageSize: 50 },
    });

    await adminGetCustomDictionaryWords(4, 2, 10);
    expect(api.get).toHaveBeenLastCalledWith('/admin/custom-dictionary-words', {
      params: { dictId: 4, page: 2, pageSize: 10 },
    });
  });

  it('骰子配置缺省返回空数组', async () => {
    expect(await adminGetSystemMonsterTypeConfigs()).toEqual([]);
    expect(await adminGetSystemMonsterCommonConfigs()).toEqual([]);
  });

  it('系统词库写操作返回实体', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1, name: 'n' } } });
    api.put.mockResolvedValueOnce({ data: { data: { id: 1, name: 'm' } } });
    api.patch.mockResolvedValueOnce({ data: { data: { id: 1, isActive: true } } });
    api.post.mockResolvedValueOnce({ data: { data: { imported: 3, fileUrl: 'u' } } });
    api.get.mockResolvedValueOnce({ data: { data: { filename: 'f', content: 'c' } } });
    api.post.mockResolvedValueOnce({ data: { data: { id: 9 } } });
    api.patch.mockResolvedValueOnce({ data: { data: { id: 4, isPublic: true } } });

    expect(await adminCreateSystemDictionary({ name: 'n' })).toEqual({ id: 1, name: 'n' });
    expect(api.post).toHaveBeenCalledWith('/admin/system-dictionaries', { name: 'n' });
    expect(await adminUpdateSystemDictionary(1, { name: 'm' })).toEqual({ id: 1, name: 'm' });
    expect(api.put).toHaveBeenCalledWith('/admin/system-dictionaries/1', { name: 'm' });
    expect(await adminSetSystemDictionaryActive(1, true)).toEqual({ id: 1, isActive: true });
    expect(api.patch).toHaveBeenCalledWith('/admin/system-dictionaries/1/active', { isActive: true });
    expect(await adminImportSystemDictionary({ filename: 'f', text: 't' })).toEqual({
      imported: 3,
      fileUrl: 'u',
    });
    expect(api.post).toHaveBeenLastCalledWith('/admin/system-dictionaries/import', {
      filename: 'f',
      text: 't',
    });
    expect(await adminExportSystemDictionary(1)).toEqual({ filename: 'f', content: 'c' });
    expect(api.get).toHaveBeenLastCalledWith('/admin/system-dictionaries/1/export');
    expect(await adminCreateSystemWord({ dictId: 1, word: 'w' })).toEqual({ id: 9 });
    expect(api.post).toHaveBeenLastCalledWith('/admin/system-dictionary-words', {
      dictId: 1,
      word: 'w',
    });
    expect(await adminSetCustomDictionaryVisibility(4, true)).toEqual({ id: 4, isPublic: true });
    expect(api.patch).toHaveBeenLastCalledWith('/admin/custom-dictionaries/4/visibility', {
      isPublic: true,
    });
  });

  it('删除类接口无返回体', async () => {
    await adminDeleteSystemDictionary(1);
    await adminDeleteSystemWord(2);
    await adminDeleteNotification(3);
    await adminDeleteUserGameData(4);
    await adminDeleteGameRecord(5);

    expect(api.delete).toHaveBeenNthCalledWith(1, '/admin/system-dictionaries/1');
    expect(api.delete).toHaveBeenNthCalledWith(2, '/admin/system-dictionary-words/2');
    expect(api.delete).toHaveBeenNthCalledWith(3, '/admin/system-notifications/3');
    expect(api.delete).toHaveBeenNthCalledWith(4, '/admin/users/4/game-data');
    expect(api.delete).toHaveBeenNthCalledWith(5, '/admin/game-records/5');
  });
});

describe('services/admin 排行榜与统计', () => {
  it('排行榜条目与字符统计透传筛选', async () => {
    await adminGetLeaderboardEntries({ userId: 1, gameMode: 'endless' });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/leaderboard-entries', {
      params: { userId: 1, gameMode: 'endless' },
    });

    await adminGetCharacterStats({ userId: 1, charType: 'en', charValue: 'a' });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/character-stats', {
      params: { userId: 1, charType: 'en', charValue: 'a' },
    });
  });

  it('按键混淆默认 limit=20', async () => {
    await adminGetKeyConfusion(5);
    expect(api.get).toHaveBeenCalledWith('/admin/key-confusion', {
      params: { userId: 5, limit: 20 },
    });
  });

  it('每日统计与快照透传用户筛选', async () => {
    await adminGetUserDailyStats({ userId: 1 });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/user-daily-stats', {
      params: { userId: 1 },
    });
    await adminGetUserInfoSnapshots({ userId: 1 });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/user-info-snapshots', {
      params: { userId: 1 },
    });
  });
});

describe('services/admin 好友与聊天', () => {
  it('好友关系与用户会话透传筛选', async () => {
    await adminGetFriendRelations({ userId: 1, friendUserId: 2, relationStatus: 1 });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/friend-relations', {
      params: { userId: 1, friendUserId: 2, relationStatus: 1 },
    });
    await adminGetUserConversations({ userId: 1 });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/user-conversations', {
      params: { userId: 1 },
    });
  });

  it('好友聊天消息要求 conversationId 并透传分页', async () => {
    await adminGetFriendChatMessages({ conversationId: 9, page: 1, pageSize: 20 });
    expect(api.get).toHaveBeenCalledWith('/admin/friend-chat-messages', {
      params: { conversationId: 9, page: 1, pageSize: 20 },
    });
  });

  it('系统通知与用户配置列表透传筛选', async () => {
    await adminGetSystemNotifications({ userId: 1, notificationType: 2, isRead: false });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/system-notifications', {
      params: { userId: 1, notificationType: 2, isRead: false },
    });

    await adminGetUserAppConfigs({ userId: 1 });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/user-app-configs', { params: { userId: 1 } });

    await adminGetUserGameModeConfigs({ userId: 1, modeName: 'endless' });
    expect(api.get).toHaveBeenNthCalledWith(3, '/admin/user-game-mode-configs', {
      params: { userId: 1, modeName: 'endless' },
    });

    await adminGetUserMonsterConfigs({ userId: 1, type: 'normal' });
    expect(api.get).toHaveBeenNthCalledWith(4, '/admin/user-monster-configs', {
      params: { userId: 1, type: 'normal' },
    });

    await adminGetUserModelParams({ userId: 1, gameMode: 'endless' });
    expect(api.get).toHaveBeenNthCalledWith(5, '/admin/user-model-params', {
      params: { userId: 1, gameMode: 'endless' },
    });

    await adminGetStringParents({ userId: 1 });
    expect(api.get).toHaveBeenNthCalledWith(6, '/admin/string-parents', { params: { userId: 1 } });
  });

  it('怪物数据分页默认 page=1/pageSize=100', async () => {
    await adminGetMonsterData(9);
    expect(api.get).toHaveBeenCalledWith('/admin/monster-data', {
      params: { recordId: 9, page: 1, pageSize: 100 },
    });
  });

  it('AI 会话与消息透传筛选', async () => {
    await adminGetAiConversations({ userId: 1, aiRobotId: 2 });
    expect(api.get).toHaveBeenNthCalledWith(1, '/admin/ai-conversations', {
      params: { userId: 1, aiRobotId: 2 },
    });
    await adminGetAiChatMessages({ conversationId: 9, page: 1, pageSize: 20 });
    expect(api.get).toHaveBeenNthCalledWith(2, '/admin/ai-chat-messages', {
      params: { conversationId: 9, page: 1, pageSize: 20 },
    });
  });
});

describe('services/admin 用户管理', () => {
  it('用户列表默认分页并在缺数据时兜底空结果', async () => {
    expect(await adminGetUsers()).toEqual({ users: [], total: 0 });
    expect(api.get).toHaveBeenCalledWith('/admin/users', {
      params: { page: 1, pageSize: 20, searchTerm: undefined },
    });

    api.get.mockResolvedValueOnce({ data: { data: { users: [{ id: 1 }], total: 1 } } });
    expect(await adminGetUsers(2, 10, '张', { role: 'admin', status: 1 })).toEqual({
      users: [{ id: 1 }],
      total: 1,
    });
    expect(api.get).toHaveBeenLastCalledWith('/admin/users', {
      params: { page: 2, pageSize: 10, searchTerm: '张', role: 'admin', status: 1 },
    });
  });

  it('角色、状态与资料更新', async () => {
    await adminUpdateUserRole(1, 'admin');
    expect(api.patch).toHaveBeenNthCalledWith(1, '/admin/users/1/role', { role: 'admin' });

    await adminUpdateUserStatus(1, 0);
    expect(api.patch).toHaveBeenNthCalledWith(2, '/admin/users/1/status', { status: 0 });

    await adminUpdateUserProfile(1, { nickname: 'n' });
    expect(api.patch).toHaveBeenNthCalledWith(3, '/admin/users/1/profile', { nickname: 'n' });
  });

  it('概览缺数据时返回全 null 结构', async () => {
    expect(await adminGetOverview()).toEqual({
      users: null,
      games: null,
      chat: null,
      dictionaries: null,
    });
    expect(api.get).toHaveBeenCalledWith('/admin/overview');
  });

  it('操作日志透传筛选', async () => {
    await adminGetOperationLogs({ page: 1, operatorId: 2, method: 'POST', success: true });
    expect(api.get).toHaveBeenCalledWith('/admin/operation-logs', {
      params: { page: 1, operatorId: 2, method: 'POST', success: true },
    });
  });
});

describe('services/admin 通知与对局', () => {
  it('发布通知返回实际条数，缺省 0', async () => {
    expect(await adminPublishNotification({ title: 't', content: 'c' })).toBe(0);
    expect(api.post).toHaveBeenCalledWith('/admin/system-notifications', {
      title: 't',
      content: 'c',
    });

    api.post.mockResolvedValueOnce({ data: { data: { count: 8 } } });
    expect(await adminPublishNotification({ title: 't', content: 'c', userId: 1 })).toBe(8);
  });

  it('对局记录默认分页并兜底空结果', async () => {
    expect(await adminGetGameRecords()).toEqual({ records: [], total: 0 });
    expect(api.get).toHaveBeenCalledWith('/admin/game-records', {
      params: { page: 1, pageSize: 20, userId: undefined, gameMode: undefined },
    });

    await adminGetGameRecords(2, 50, 1, 'endless');
    expect(api.get).toHaveBeenLastCalledWith('/admin/game-records', {
      params: { page: 2, pageSize: 50, userId: 1, gameMode: 'endless' },
    });
  });

  it('更新对局记录透传局部字段', async () => {
    await adminUpdateGameRecord(9, { totalScore: 100 });
    expect(api.patch).toHaveBeenCalledWith('/admin/game-records/9', { totalScore: 100 });
  });

  it('AI 用量默认近 7 天', async () => {
    await adminGetAiUsage();
    expect(api.get).toHaveBeenCalledWith('/admin/ai-usage', { params: { days: 7 } });

    await adminGetAiUsage(30);
    expect(api.get).toHaveBeenLastCalledWith('/admin/ai-usage', { params: { days: 30 } });
  });
});

describe('services/admin 模型适配日志', () => {
  it('适配日志缺数据时兜底空列表与 0', async () => {
    expect(await adminGetUserModelAdaptLogs({ userId: 1 })).toEqual({ logs: [], total: 0 });
    expect(api.get).toHaveBeenCalledWith('/admin/user-model-adapt-logs', { params: { userId: 1 } });

    api.get.mockResolvedValueOnce({ data: { data: { logs: [{ logId: 1 }], total: 1 } } });
    expect(await adminGetUserModelAdaptLogs({ gameMode: 'endless' })).toEqual({
      logs: [{ logId: 1 }],
      total: 1,
    });
  });

  it('趋势接口缺数据时兜底空数组', async () => {
    expect(
      await adminGetAdaptLogsTrend({ userId: 1, startDate: 'a', endDate: 'b' }),
    ).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/admin/user-model-adapt-logs/trend', {
      params: { userId: 1, startDate: 'a', endDate: 'b' },
    });
  });
});

describe('services/admin 怪物配置与规则', () => {
  it('怪物配置列表与更新', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ type: 'normal' }] } });

    expect(await getMonsterConfigs()).toEqual([{ type: 'normal' }]);
    expect(api.get).toHaveBeenCalledWith('/admin/monster-configs');

    await updateMonsterConfig('normal', { score: 2 });
    expect(api.patch).toHaveBeenCalledWith('/admin/monster-configs/normal', { score: 2 });
  });

  it('遗留规则项缺数据时返回空对象', async () => {
    expect(await adminGetRules('difficulty-params')).toEqual({});
    expect(api.get).toHaveBeenCalledWith('/admin/difficulty-params');
  });

  it('规则读取、草稿与发布', async () => {
    api.get.mockResolvedValueOnce({
      data: { data: { ruleKey: 'difficulty', version: 1, status: 'draft', payload: {} } },
    });
    api.put.mockResolvedValueOnce({ data: { data: { version: 2, status: 'draft' } } });
    api.post.mockResolvedValueOnce({ data: { data: { published: true } } });

    expect(await adminGetGameRule('difficulty')).toEqual({
      ruleKey: 'difficulty',
      version: 1,
      status: 'draft',
      payload: {},
    });
    expect(api.get).toHaveBeenCalledWith('/admin/game-rules/difficulty');
    expect(await adminSaveGameRuleDraft('difficulty', { a: 1 })).toEqual({
      version: 2,
      status: 'draft',
    });
    expect(api.put).toHaveBeenCalledWith('/admin/game-rules/difficulty', { payload: { a: 1 } });
    expect(await adminPublishGameRule('difficulty', 2)).toEqual({ published: true });
    expect(api.post).toHaveBeenCalledWith('/admin/game-rules/difficulty/publish', { version: 2 });
  });

  it('版本列表、回滚与灰度操作', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ version: 1 }] } });
    api.post.mockResolvedValueOnce({ data: { data: { rolled: true } } });
    api.put.mockResolvedValueOnce({
      data: { data: { ruleKey: 'genetic', grayVersions: [{ version: 2, percent: 10, userIds: [] }] } },
    });
    api.delete.mockResolvedValueOnce({ data: { data: { ruleKey: 'genetic', grayVersions: [] } } });

    expect(await adminGetGameRuleVersions('genetic')).toEqual([{ version: 1 }]);
    expect(api.get).toHaveBeenCalledWith('/admin/game-rules/genetic/versions');
    expect(await adminRollbackGameRule('genetic', 1)).toEqual({ rolled: true });
    expect(api.post).toHaveBeenCalledWith('/admin/game-rules/genetic/rollback', { version: 1 });
    expect(await adminSetGameRuleGray('genetic', 2, 10, [1])).toEqual({
      ruleKey: 'genetic',
      grayVersions: [{ version: 2, percent: 10, userIds: [] }],
    });
    expect(api.put).toHaveBeenCalledWith('/admin/game-rules/genetic/gray', {
      version: 2,
      percent: 10,
      userIds: [1],
    });
    expect(await adminClearGameRuleGray('genetic')).toEqual({
      ruleKey: 'genetic',
      grayVersions: [],
    });
    expect(api.delete).toHaveBeenCalledWith('/admin/game-rules/genetic/gray');
  });

  it('仿真默认不带候选与版本参数', async () => {
    await adminSimulateGameRule([90], [1], 5);
    expect(api.post).toHaveBeenCalledWith('/admin/game-rules/simulate', {
      accuracies: [90],
      speeds: [1],
      rounds: 5,
    });

    api.post.mockClear();
    await adminSimulateGameRule([90], [1], 5, { a: 1 }, { key: 'genetic', version: 3 });
    expect(api.post).toHaveBeenCalledWith('/admin/game-rules/simulate', {
      accuracies: [90],
      speeds: [1],
      rounds: 5,
      key: 'genetic',
      version: 3,
      payload: { a: 1 },
    });
  });

  it('配置补丁接口按各自路径提交', async () => {
    await adminPatchMonsterTypeConfig(1, { score: 2 });
    await adminPatchMonsterCommonConfig(2, { minSpeed: 3 });
    await adminPatchModelConstant(3, { value: 1 });
    await adminPatchModelInitParam(4, { value: 2 });

    expect(api.patch).toHaveBeenNthCalledWith(1, '/admin/system-monster-type-configs/1', {
      score: 2,
    });
    expect(api.patch).toHaveBeenNthCalledWith(2, '/admin/system-monster-common-configs/2', {
      minSpeed: 3,
    });
    expect(api.patch).toHaveBeenNthCalledWith(3, '/admin/model-constants/3', { value: 1 });
    expect(api.patch).toHaveBeenNthCalledWith(4, '/admin/model-init-params/4', { value: 2 });
  });
});
