/**
 * 启动台宫格：按 manifest.category 分组渲染应用卡片，支持关键字过滤。
 * 数据源固定为 enabledApps(ctx)（由调用方传入），本组件不做任何请求。
 */
import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Search } from 'lucide-react';
import { APP_CATEGORIES } from '@/workbench/types';
import type { WorkbenchAppManifest } from '@/workbench/types';

/** 分组展示名（与 APP_CATEGORIES 枚举一一对应）；未声明 category 的应用归入兜底组，置底显示 */
const CATEGORY_LABELS: Record<(typeof APP_CATEGORIES)[number], string> = {
  game: '训练',
  social: '沟通',
  ai: '智能',
  lab: '实验室',
  civ: '文明',
  tool: '工具',
  biz: '管理',
};

const UNCATEGORIZED_KEY = '__uncategorized__';

export default function AppsDashboard({ apps }: { apps: WorkbenchAppManifest[] }) {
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
      const key = app.category ?? UNCATEGORIZED_KEY;
      const bucket = byKey.get(key);
      if (bucket) bucket.push(app);
      else byKey.set(key, [app]);
    }
    // 分组顺序 = 枚举声明顺序 + 未分类兜底置底；组内沿用 registry 的 order 升序
    return ([...APP_CATEGORIES, UNCATEGORIZED_KEY] as const)
      .filter((key) => byKey.has(key))
      .map((key) => ({
        key,
        label: key === UNCATEGORIZED_KEY ? '未分类' : CATEGORY_LABELS[key],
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
              {group.apps.map((app) => (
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
              ))}
            </div>
          </div>
        ))
      )}
    </section>
  );
}
