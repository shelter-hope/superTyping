// 管理员页面
import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Button } from '@/components/ui/button';
import {
  Users,
  FileText,
  Bug,
  LayoutDashboard,
  TrendingUp,
  SlidersHorizontal,
  BookOpen,
  BarChart3,
  Megaphone,
  ScrollText,
  Settings2,
  FlaskConical,
  Microscope,
  KeyRound,
  Gauge,
  type LucideIcon,
} from 'lucide-react';
import GameRuleManagement from '@/components/admin/GameRuleManagement';
import UserManagement from '@/components/admin/UserManagement';
import GameRecordManagement from '@/components/admin/GameRecordManagement';
import MonsterConfigManagement from '@/components/admin/MonsterConfigManagement';
import AdaptLogTrend from '@/components/admin/AdaptLogTrend';
import AdaptLogHistory from '@/components/admin/AdaptLogHistory';
import SystemParamsManagement from '@/components/admin/SystemParamsManagement';
import SystemDictionaryManagement from '@/components/admin/SystemDictionaryManagement';
import LeaderboardManagement from '@/components/admin/LeaderboardManagement';
import CharacterStatsOverview from '@/components/admin/CharacterStatsOverview';
import KeyConfusionManagement from '@/components/admin/KeyConfusionManagement';
import NotificationManagement from '@/components/admin/NotificationManagement';
import OperationLogView from '@/components/admin/OperationLogView';
import ApiKeyManagement from '@/components/admin/ApiKeyManagement';
import AdvancedConfigManagement from '@/components/admin/AdvancedConfigManagement';
import LabManagement from '@/components/admin/LabManagement';
import AiUsageOverview from '@/components/admin/AiUsageOverview';
import { adminGetOverview, type AdminOverview } from '@/services/admin';
import { useToast } from '@/hooks/use-toast';
import { useAuth } from '@/contexts/AuthContext';
import {
  ADMIN_DOMAIN_LABELS,
  ADMIN_DOMAIN_ORDER,
  ADMIN_TAB_DOMAINS,
  canAccessAdminTab,
  hasAdminPermission,
  roleAdminDomains,
  type AdminTabId,
} from '@/features/admin/adminDomains';
import { USER_ROLE_LABELS } from '@/features/auth/roles';

interface AdminTab {
  id: AdminTabId;
  name: string;
  icon: LucideIcon;
}

const TABS: AdminTab[] = [
  { id: 'dashboard', name: '数据概览', icon: LayoutDashboard },
  { id: 'users', name: '用户管理', icon: Users },
  { id: 'records', name: '游戏记录', icon: FileText },
  { id: 'monsters', name: '怪物配置', icon: Bug },
  { id: 'trend', name: 'Dₜ趋势', icon: TrendingUp },
  { id: 'systemParams', name: '系统参数', icon: SlidersHorizontal },
  { id: 'apiKeys', name: '开放 API Key', icon: KeyRound },
  { id: 'advanced', name: '高级配置', icon: Settings2 },
  { id: 'systemDicts', name: '系统词库', icon: BookOpen },
  { id: 'leaderboard', name: '排行榜条目', icon: BarChart3 },
  { id: 'charStats', name: '字符统计', icon: BarChart3 },
  { id: 'aiUsage', name: 'AI 用量', icon: Gauge },
  { id: 'keyConfusion', name: '按键混淆', icon: KeyRound },
  { id: 'notifications', name: '系统公告', icon: Megaphone },
  { id: 'logs', name: '操作日志', icon: ScrollText },
  { id: 'rules', name: '规则引擎', icon: FlaskConical },
  { id: 'lab', name: '实验室管理', icon: Microscope },
];

export default function AdminPage() {
  const [params, setParams] = useSearchParams();
  const { profile } = useAuth();
  // 导航按权限点过滤；服务端 AdminDomainPolicy + AdminRolePermissions 仍会二次校验（前端过滤不作为安全边界）。
  const allowedDomains = roleAdminDomains(profile?.role);
  const visibleTabs = TABS.filter((tab) => canAccessAdminTab(profile?.role, tab.id));
  const readOnlyRole = profile?.role === 'support' || profile?.role === 'content_reviewer';
  const requestedTab = params.get('tab') as AdminTabId | null;
  const activeTab = requestedTab && visibleTabs.some((tab) => tab.id === requestedTab)
    ? requestedTab
    : visibleTabs[0]?.id;
  function setActiveTab(tab: AdminTabId) {
    setParams({ tab });
  }
  const roleLabel = profile?.role ? USER_ROLE_LABELS[profile.role] : null;

  return (
    <div className="flex min-h-[calc(100vh-4rem)] flex-col md:flex-row">
      <aside className="border-b border-border md:w-60 md:shrink-0 md:border-b-0 md:border-r">
        <div className="px-4 py-5 md:px-6">
          <div className="flex items-center gap-3">
            <span className="status-light mt-0.5" />
            <span className="label-mono text-muted-foreground">后台 · ADMIN</span>
          </div>
          <h2 className="mt-3 font-serif text-xl leading-none">管理台</h2>
          {roleLabel ? (
            <p className="mt-2 text-[12px] text-muted-foreground">{roleLabel}</p>
          ) : null}

          <nav className="mt-5 space-y-3 border-t border-border pt-3 md:space-y-4">
            {ADMIN_DOMAIN_ORDER.filter((domain) => allowedDomains.includes(domain)).map((domain) => (
              <div key={domain}>
                <p className="label-mono text-[11px] text-muted-foreground">
                  {ADMIN_DOMAIN_LABELS[domain]}
                </p>
                <div className="mt-1 flex gap-1 overflow-x-auto md:block">
                  {visibleTabs
                    .filter((tab) => ADMIN_TAB_DOMAINS[tab.id] === domain)
                    .map((tab) => {
                      const Icon = tab.icon;
                      const active = activeTab === tab.id;
                      return (
                        <button
                          key={tab.id}
                          type="button"
                          onClick={() => setActiveTab(tab.id)}
                          className={`flex shrink-0 items-center gap-2 border-b border-transparent px-2 py-2 text-left text-[13px] transition-colors md:w-full md:justify-between md:px-0 ${
                            active
                              ? 'text-foreground'
                              : 'text-muted-foreground hover:text-foreground'
                          }`}
                        >
                          <span className="flex items-center gap-2">
                            <Icon className="h-3.5 w-3.5" strokeWidth={1.6} />
                            {tab.name}
                          </span>
                          {active ? <span className="text-[12px] text-accent">●</span> : null}
                        </button>
                      );
                    })}
                </div>
              </div>
            ))}
          </nav>
        </div>
      </aside>

      <main className="min-w-0 flex-1 px-4 py-8 md:px-10">
        {activeTab === undefined ? (
          <div className="border border-border px-6 py-10">
            <p className="label-mono text-muted-foreground">访问受限</p>
            <h1 className="mt-2 font-serif text-2xl">当前账号没有后台分区权限</h1>
            <p className="mt-2 text-sm text-muted-foreground">
              请联系超级管理员分配平台管理、内容运营、数据分析、客服或内容审核角色。
            </p>
          </div>
        ) : null}
        {activeTab && readOnlyRole ? (
          <p className="mb-5 border border-border px-4 py-3 text-[13px] text-muted-foreground">
            当前角色为只读：可查看本分区数据，修改动作需由对应管理员完成。
          </p>
        ) : null}
        {activeTab === 'dashboard' && <DashboardView />}
        {activeTab === 'users' && (
          <UserManagement readOnly={!hasAdminPermission(profile?.role, 'platform.users.write')} />
        )}
        {activeTab === 'records' && <GameRecordManagement />}
        {activeTab === 'monsters' && (
          <MonsterConfigManagement
            readOnly={!hasAdminPermission(profile?.role, 'content.monster.write')}
          />
        )}
        {activeTab === 'trend' && (
          <div className="space-y-6">
            <AdaptLogTrend />
            <AdaptLogHistory />
          </div>
        )}
        {activeTab === 'systemParams' && <SystemParamsManagement />}
        {activeTab === 'apiKeys' && <ApiKeyManagement />}
        {activeTab === 'advanced' && <AdvancedConfigManagement />}
        {activeTab === 'systemDicts' && (
          <SystemDictionaryManagement
            readOnly={!hasAdminPermission(profile?.role, 'content.dict.write')}
          />
        )}
        {activeTab === 'leaderboard' && <LeaderboardManagement />}
        {activeTab === 'charStats' && <CharacterStatsOverview />}
        {activeTab === 'aiUsage' && <AiUsageOverview />}
        {activeTab === 'keyConfusion' && <KeyConfusionManagement />}
        {activeTab === 'notifications' && (
          <NotificationManagement
            readOnly={!hasAdminPermission(profile?.role, 'content.notice.write')}
          />
        )}
        {activeTab === 'logs' && <OperationLogView />}
        {activeTab === 'rules' && (
          <GameRuleManagement readOnly={!hasAdminPermission(profile?.role, 'content.rule.write')} />
        )}
        {activeTab === 'lab' && <LabManagement />}
      </main>
    </div>
  );
}

function StatCell({ title, value, sub }: { title: string; value: number | undefined; sub?: string }) {
  return (
    <div className="border-b border-r border-border px-5 py-5">
      <div className="label-mono text-muted-foreground">{title}</div>
      <div className="mono-num mt-3 text-[32px] leading-none">{value ?? '—'}</div>
      {sub ? <p className="mono-num mt-2 text-[12px] text-muted-foreground">{sub}</p> : null}
    </div>
  );
}

function DashboardView() {
  const [overview, setOverview] = useState<AdminOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const { toast } = useToast();
  const initializedRef = useRef(false);
  const requestIdRef = useRef(0);

  useEffect(() => {
    // StrictMode 开发态会重复执行 effect，首屏只请求一次（F-22）
    if (initializedRef.current) return;
    initializedRef.current = true;
    void load();
  }, []);

  async function load() {
    // 请求序号守卫：刷新/卸载后丢弃过期响应（F-10）
    const requestId = ++requestIdRef.current;
    setLoading(true);
    try {
      const data = await adminGetOverview();
      if (requestId === requestIdRef.current) setOverview(data);
    } catch (e) {
      if (requestId !== requestIdRef.current) return;
      toast({ title: '加载概览失败', description: e instanceof Error ? e.message : '未知错误', variant: 'destructive' });
    } finally {
      if (requestId === requestIdRef.current) setLoading(false);
    }
  }

  const users = overview?.users;
  const games = overview?.games;
  const chat = overview?.chat;
  const dictionaries = overview?.dictionaries;
  const unavailable = overview
    ? [!users && '用户服务', !games && '游戏服务', !chat && '聊天服务', !dictionaries && '词库服务'].filter(Boolean)
    : [];

  return (
    <div>
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-4">
        <div>
          <span className="label-mono text-muted-foreground">总览 · OVERVIEW</span>
          <h1 className="mt-2 font-serif text-[28px] leading-none">数据概览</h1>
          <p className="mt-2 text-[13px] text-muted-foreground">系统运行状态与关键指标（「今日」按服务器时区计算）</p>
        </div>
        <Button variant="outline" size="sm" onClick={load} disabled={loading}>
          {loading ? '刷新中…' : '刷新'}
        </Button>
      </div>

      {unavailable.length > 0 ? (
        <p className="mt-4 text-[13px] text-accent">
          以下服务暂不可用，对应数据未显示：{unavailable.join('、')}
        </p>
      ) : null}

      <div className="mt-8 grid border-l border-t border-border sm:grid-cols-2 xl:grid-cols-4">
        <StatCell title="用户总数" value={users?.userCount} sub={users ? `今日新增 ${users.newUsersToday}` : undefined} />
        <StatCell title="今日活跃" value={users?.activeUsersToday} sub="今日有登录记录" />
        <StatCell title="已禁用账号" value={users?.disabledUsers} />
        <StatCell title="今日游戏人数" value={games?.playersToday} />
        <StatCell title="游戏记录总数" value={games?.recordCount} sub={games ? `今日 ${games.recordsToday} 局` : undefined} />
        <StatCell title="聊天消息总数" value={chat?.messageCount} sub={chat ? `今日 ${chat.messagesToday} 条` : undefined} />
        <StatCell
          title="词库数量"
          value={dictionaries ? dictionaries.systemDictionaryCount + dictionaries.customDictionaryCount : undefined}
          sub={dictionaries ? `系统 ${dictionaries.systemDictionaryCount} / 自定义 ${dictionaries.customDictionaryCount}` : undefined}
        />
        <StatCell title="已发送通知" value={chat?.notificationCount} />
      </div>
    </div>
  );
}
