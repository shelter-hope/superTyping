/**
 * 应用内二级导航：渲染当前应用 Manifest 中 appNav:true 的路由（消息/好友、概览/档案…）。
 * 之前仅声明未消费，导致「好友」等页面没有可见入口；移动端横向滚动，不影响沉浸式页面。
 */
import { Link, useLocation } from 'react-router-dom';
import { findAppByPath } from '@/workbench/registry';

export default function AppNav() {
  const location = useLocation();
  const app = findAppByPath(location.pathname);
  if (!app) return null;

  const items = app.routes
    .filter((route) => route.appNav)
    .map((route) => ({
      name: route.name,
      to: route.path ? `${app.basePath}/${route.path}` : app.basePath,
    }));
  if (items.length === 0) return null;

  // 最长前缀命中：/apps/typing/profile 同时满足概览与档案，取更具体的一项高亮
  const active = items
    .filter((item) => location.pathname === item.to || location.pathname.startsWith(`${item.to}/`))
    .sort((a, b) => b.to.length - a.to.length)[0]?.to;

  return (
    <nav aria-label={`${app.title}应用内导航`} className="border-b border-border bg-background">
      <div className="container flex gap-5 overflow-x-auto py-1 [scrollbar-width:none] sm:gap-7 [&::-webkit-scrollbar]:hidden">
        {items.map((item) => {
          const isActive = item.to === active;
          return (
            <Link
              key={item.to}
              to={item.to}
              aria-current={isActive ? 'page' : undefined}
              className={`shrink-0 border-b-2 py-2 text-[12.5px] tracking-[0.02em] transition-colors ${
                isActive
                  ? 'border-foreground text-foreground'
                  : 'border-transparent text-muted-foreground hover:border-border hover:text-foreground'
              }`}
            >
              {item.name}
            </Link>
          );
        })}
      </div>
    </nav>
  );
}
