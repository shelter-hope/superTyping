/**
 * 启动台宫格：按 manifest.category 映射到产品线后分组渲染，支持关键字过滤。
 * 数据源固定为 enabledApps(ctx)（由调用方传入），本组件不做任何请求。
 */
import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Lock, Search } from 'lucide-react';
import type { AppCategory, WorkbenchAppManifest } from '@/workbench/types';

/** 产品线：启动台按产品线聚合展示，同一产品线可包含多个应用分类（如实验室与文明树归入「探索」） */
type ProductLineKey = 'training' | 'communication' | 'intelligence' | 'exploration' | 'tools' | 'management';

const CATEGORY_TO_PRODUCT_LINE: Record<AppCategory, ProductLineKey> = {
  game: 'training',
  social: 'communication',
  ai: 'intelligence',
  lab: 'exploration',
  civ: 'exploration',
  tool: 'tools',
  biz: 'management',
};

/** 产品线展示顺序与分组名；未声明 category 的应用归入兜底组，置底显示 */
const PRODUCT_LINES: { key: ProductLineKey; label: string }[] = [
  { key: 'training', label: '训练' },
  { key: 'communication', label: '沟通' },
  { key: 'intelligence', label: '智能' },
  { key: 'exploration', label: '探索' },
  { key: 'tools', label: '工具' },
  { key: 'management', label: '管理' },
];

const UNCATEGORIZED_KEY = '__uncategorized__';

interface AppsDashboardProps {
  apps: WorkbenchAppManifest[];
  /** 返回 null 表示可进入；返回文案表示入口锁定（未登录/无权限），卡片置灰但仍展示 */
  lockLabel?: (app: WorkbenchAppManifest) => string | null;
}

export default function AppsDashboard({ apps, lockLabel }: AppsDashboardProps) {
  const [keyword, setKeyword] = useState('');

  const groups = useMemo(() => {
    const kw = keyword.trim().toLowerCase();
    // 过滤在分组前做，保证各分组计数与总数一致
    const matched = kw
      ? apps.filter(
          (app) =>
            app.title.toLowerCase().includes(kw) ||
            app.blurb.toLowerCase().includes(kw) ||
            app.id.toLowerCase().includes(kw)
        )
      : apps;

    const byKey = new Map<string, WorkbenchAppManifest[]>();
    for (const app of matched) {
      const key = app.category ? CATEGORY_TO_PRODUCT_LINE[app.category] : UNCATEGORIZED_KEY;
      const bucket = byKey.get(key);
      if (bucket) bucket.push(app);
      else byKey.set(key, [app]);
    }
    // 分组顺序 = 产品线声明顺序 + 未分类兜底置底；组内沿用 registry 的 order 升序
    return [...PRODUCT_LINES.map((line) => line.key), UNCATEGORIZED_KEY]
      .filter((key) => byKey.has(key))
      .map((key) => ({
        key,
        label:
          key === UNCATEGORIZED_KEY
            ? '未分类'
            : PRODUCT_LINES.find((line) => line.key === key)?.label ?? key,
        apps: byKey.get(key) ?? [],
      }));
  }, [apps, keyword]);

  return (
    <section>
      <div className="flex items-baseline justify-between border-b border-border pb-2">
        <h2 className="font-serif text-lg">应用</h2>
        <div className="flex items-center gap-3">
          <label className="relative flex items-center">
            <Search className="pointer-events-none absolute left-2 size-3.5 text-muted-foreground" aria-hidden />
            <span className="sr-only">搜索应用</span>
            <input
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
              placeholder="搜索应用"
              className="h-8 w-40 border border-border bg-background pl-7 pr-2 text-[12.5px] outline-none placeholder:text-muted-foreground focus:border-accent"
            />
          </label>
          <span className="label-mono text-[12px]">{apps.length} apps</span>
        </div>
      </div>

      {apps.length === 0 ? (
        <p className="mt-6 text-[13px] text-muted-foreground">暂无可用应用。</p>
      ) : groups.length === 0 ? (
        <p className="mt-6 text-[13px] text-muted-foreground">没有匹配「{keyword}」的应用。</p>
      ) : (
        groups.map((group) => (
          <div key={group.key} className="mt-6 first:mt-4">
            <div className="flex items-baseline gap-3">
              <h3 className="section-eyebrow">{group.label}</h3>
              <span className="rule h-px flex-1" aria-hidden />
              <span className="label-mono text-[12px] text-muted-foreground">{group.apps.length}</span>
            </div>
            <div className="motion-stagger mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {group.apps.map((app) => {
                const lock = lockLabel?.(app) ?? null;
                if (lock) {
                  return (
                    <div
                      key={app.id}
                      aria-disabled
                      className="border border-dashed border-border bg-muted/20 p-4"
                    >
                      <div className="flex items-baseline justify-between gap-2">
                        <h4 className="font-serif text-[17px] leading-none text-muted-foreground">
                          {app.title}
                        </h4>
                        <span className="label-mono flex shrink-0 items-center gap-1 text-[12px] text-muted-foreground">
                          <Lock className="size-3" aria-hidden />
                          {lock}
                        </span>
                      </div>
                      <p className="mt-3 text-[12.5px] leading-5 text-muted-foreground">{app.blurb}</p>
                    </div>
                  );
                }
                return (
                  <Link
                    key={app.id}
                    to={app.homePath}
                    className="group motion-lift border border-border bg-card p-4 hover:border-accent"
                  >
                    <div className="flex items-baseline justify-between gap-2">
                      <h4 className="font-serif text-[17px] leading-none group-hover:text-accent">{app.title}</h4>
                      <span className="label-mono text-[12px] text-muted-foreground">{app.id}</span>
                    </div>
                    <p className="mt-3 text-[12.5px] leading-5 text-muted-foreground">{app.blurb}</p>
                  </Link>
                );
              })}
            </div>
          </div>
        ))
      )}
    </section>
  );
}
