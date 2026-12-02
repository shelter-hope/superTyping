/**
 * Shell 命令面板（Ctrl+K / Cmd+K）：聚合「应用 + 最近活动 + 应用内搜索注册条目」三类来源。
 * 全局快捷键在此监听；选择条目仅做路由跳转，不承载业务动作。
 */
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AppWindow, History } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import {
  CommandDialog,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
  CommandSeparator,
} from '@/components/ui/command';
import { enabledApps } from '@/workbench/registry';
import { loadRecentActivity } from '@/workbench/activity';
import { loadSearchItems } from '@/workbench/search';
import type { ActivityItem } from '@/workbench/types';
import type { WorkbenchSearchItem } from '@/workbench/search';

/** 受控组件：开关状态由 Shell（Header）持有，快捷键与按钮两个入口都能打开 */
export default function CommandPalette({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const { user, isAdmin } = useAuth();
  const navigate = useNavigate();
  const [activity, setActivity] = useState<ActivityItem[]>([]);
  const [searchItems, setSearchItems] = useState<WorkbenchSearchItem[]>([]);
  const ctx = { user, isAdmin };
  const apps = enabledApps(ctx);

  useEffect(() => {
    // Ctrl+K 为全局快捷键，浏览器默认行为（地址栏聚焦）一并屏蔽
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'k' && (event.metaKey || event.ctrlKey)) {
        event.preventDefault();
        onOpenChange(!open);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onOpenChange]);

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    // 打开时并行拉取动态条目；应用列表来自静态注册表无需请求
    Promise.all([loadRecentActivity(ctx), loadSearchItems(ctx)]).then(
      ([activityItems, registeredItems]) => {
        if (cancelled) return;
        setActivity(activityItems);
        setSearchItems(registeredItems);
      }
    );
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, user?.userId, isAdmin]);

  const run = useCallback(
    (href: string) => {
      onOpenChange(false);
      navigate(href);
    },
    [navigate, onOpenChange]
  );

  return (
    <CommandDialog
      open={open}
      onOpenChange={onOpenChange}
      title="全局搜索"
      description="搜索应用与最近活动"
    >
      <CommandInput placeholder="搜索应用、最近活动…" />
      <CommandList>
        <CommandEmpty>没有匹配的结果。</CommandEmpty>
        <CommandGroup heading="应用">
          {apps.map((app) => (
            <CommandItem key={app.id} onSelect={() => run(app.homePath)}>
              <AppWindow />
              <span>{app.title}</span>
              <span className="label-mono ml-auto text-[12px] text-muted-foreground">{app.id}</span>
            </CommandItem>
          ))}
        </CommandGroup>
        {searchItems.length > 0 && (
          <>
            <CommandSeparator />
            <CommandGroup heading="应用内搜索">
              {searchItems.map((item) => (
                <CommandItem key={item.id} onSelect={() => run(item.href)}>
                  <span>{item.title}</span>
                  {item.subtitle && (
                    <span className="truncate text-[12px] text-muted-foreground">{item.subtitle}</span>
                  )}
                  <span className="label-mono ml-auto text-[12px] text-muted-foreground">{item.appId}</span>
                </CommandItem>
              ))}
            </CommandGroup>
          </>
        )}
        {activity.length > 0 && (
          <>
            <CommandSeparator />
            <CommandGroup heading="最近活动">
              {activity.map((item) => (
                <CommandItem key={item.id} onSelect={() => run(item.href)}>
                  <History />
                  <span>{item.title}</span>
                  {item.subtitle && (
                    <span className="mono-num truncate text-[12px] text-muted-foreground">{item.subtitle}</span>
                  )}
                  <span className="label-mono ml-auto text-[12px] text-muted-foreground">{item.appId}</span>
                </CommandItem>
              ))}
            </CommandGroup>
          </>
        )}
      </CommandList>
    </CommandDialog>
  );
}
