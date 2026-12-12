import { useEffect, useState, useSyncExternalStore } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import ParallaxScene from '@/components/common/ParallaxScene';
import AppsDashboard from '@/components/common/workbench-shell/AppsDashboard';
import { loadRecentActivity } from '@/workbench/activity';
import { launcherApps } from '@/workbench/registry';
import type { ActivityItem, WorkbenchAppManifest } from '@/workbench/types';
import {
  getRemoteAppsVersion,
  subscribeRemoteApps,
} from '@/workbench/registry.remote';

export default function LauncherPage() {
  const { user, isAdmin } = useAuth();
  const ctx = { user, isAdmin };
  // 远程清单版本订阅：清单到达/清空时重渲染，宫格随之增删远程应用入口
  useSyncExternalStore(subscribeRemoteApps, getRemoteAppsVersion);
  // 入口始终全量展示：未登录/无权限的卡片标记为锁定，不再从宫格里消失
  const apps = launcherApps();
  const lockLabel = (app: WorkbenchAppManifest): string | null => {
    const enabled = typeof app.enabled === 'function' ? app.enabled(ctx) : app.enabled;
    if (enabled) return null;
    return user ? '无访问权限' : '登录后可用';
  };
  const [activity, setActivity] = useState<ActivityItem[]>([]);

  useEffect(() => {
    let cancelled = false;
    loadRecentActivity(ctx).then((items) => {
      if (!cancelled) setActivity(items);
    });
    return () => {
      cancelled = true;
    };
  }, [user?.userId, isAdmin]);

  return (
    <PageBody>
      <div className="relative">
        <ParallaxScene
          variant="banner"
          className="pointer-events-none absolute -top-6 right-0 hidden h-[220px] w-[380px] opacity-90 md:block"
        />
        <PageHeader
          eyebrow="工作台 · WORKBENCH"
          title="工作台"
          description="选择一个应用进入：键域训练、IM 沟通、AI 智能体、3D 文明树、群体智能实验室与管理后台。"
        />
      </div>

      <AppsDashboard apps={apps} lockLabel={lockLabel} />

      <section className="mt-12">
        <div className="flex items-baseline justify-between border-b border-border pb-2">
          <h2 className="font-serif text-lg">最近活动</h2>
          <span className="label-mono text-[12px]">cross-app</span>
        </div>
        {activity.length === 0 ? (
          <p className="mt-6 text-[13px] text-muted-foreground">
            {user ? '暂无跨应用动态。去打一局或保存一次 Lab 实验吧。' : '登录后可聚合对局与实验快照。'}
          </p>
        ) : (
          <ul className="motion-stagger mt-2 divide-y divide-border border-t border-border">
            {activity.map((item) => (
              <li key={item.id}>
                <Link to={item.href} className="flex items-baseline justify-between gap-4 py-3 hover:text-accent">
                  <div className="min-w-0">
                    <p className="truncate text-[14px]">{item.title}</p>
                    {item.subtitle && (
                      <p className="mono-num mt-1 truncate text-[12px] text-muted-foreground">{item.subtitle}</p>
                    )}
                  </div>
                  <span className="label-mono shrink-0 text-[12px] text-muted-foreground">{item.appId}</span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </PageBody>
  );
}
