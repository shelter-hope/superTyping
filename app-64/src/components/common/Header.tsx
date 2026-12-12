// 工作台顶栏（Shell 骨架）：品牌 + AppSwitcher + 全局搜索/通知中心/账户菜单
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { Button } from '@/components/ui/button';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { User, LogOut, Settings, Shield, Search } from 'lucide-react';
import { useToast } from '@/hooks/use-toast';
import UserAvatar from '@/components/profile/UserAvatar';
import { getDisplayName } from '@/lib/avatars';
import AppSwitcher from '@/components/common/AppSwitcher';
import ThemeSwitcher from '@/components/common/ThemeSwitcher';
import CommandPalette from '@/components/common/workbench-shell/CommandPalette';
import NotificationBell from '@/components/common/workbench-shell/NotificationBell';
import { enabledApps } from '@/workbench/registry';

export default function Header() {
  const { user, profile, signOut, isAdmin } = useAuth();
  const navigate = useNavigate();
  const { toast } = useToast();
  // 命令面板开关由顶栏持有：快捷键（面板内部）与搜索按钮（此处）两个入口共用
  const [paletteOpen, setPaletteOpen] = useState(false);
  const apps = enabledApps({ user, isAdmin });

  async function handleSignOut() {
    try {
      await signOut();
      toast({
        title: '已退出登录',
        description: '下次训练见。',
      });
      navigate('/');
    } catch (error) {
      toast({
        title: '退出失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  return (
    <header className="sticky top-0 z-50 w-full border-b border-border bg-background">
      <div className="container flex h-[60px] items-center justify-between gap-3 sm:gap-6">
        <div className="flex min-w-0 items-center gap-3 lg:gap-6">
          <Link to="/" className="group flex items-baseline gap-2">
            <span className="mb-[3px] h-[6px] w-[6px] shrink-0 rounded-full bg-accent" aria-hidden />
            <span className="display-serif whitespace-nowrap text-[17px] tracking-[0.02em]">工作台</span>
            <span className="label-mono hidden text-[12px] text-ink-tertiary lg:inline">
              workbench
            </span>
          </Link>

          <details className="relative md:hidden">
            <summary className="label-mono cursor-pointer list-none border border-border px-2 py-1 text-[12px] text-foreground">
              应用
            </summary>
            <div className="absolute left-0 z-50 mt-2 flex w-52 flex-col border border-border bg-popover p-1 shadow-sm">
              {apps.map((app) => (
                <Link
                  key={app.id}
                  to={app.homePath}
                  className="px-3 py-2 text-[13px] text-foreground hover:bg-muted"
                >
                  {app.title}
                </Link>
              ))}
            </div>
          </details>

          <AppSwitcher />
        </div>

        <div className="flex shrink-0 items-center gap-2 sm:gap-3">
          <ThemeSwitcher />
          <button
            type="button"
            onClick={() => setPaletteOpen(true)}
            aria-label="全局搜索（Ctrl+K）"
            className="flex h-9 items-center gap-2 border border-border px-2 text-muted-foreground transition-colors hover:border-accent hover:text-foreground"
          >
            <Search className="size-4" />
            <span className="label-mono hidden text-[12px] lg:inline">Ctrl+K</span>
          </button>
          {user ? <NotificationBell /> : null}
          {user ? (
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button variant="ghost" size="sm" className="h-9 gap-2 px-2">
                  <UserAvatar profile={profile} size="sm" />
                  <span className="hidden max-w-[9rem] truncate text-[13px] sm:inline">
                    {getDisplayName(profile)}
                  </span>
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end" className="w-48">
                <DropdownMenuItem onClick={() => navigate('/apps/typing/profile')}>
                  <User className="w-4 h-4 mr-2" />
                  个人信息
                </DropdownMenuItem>
                <DropdownMenuItem onClick={() => navigate('/apps/typing/settings')}>
                  <Settings className="w-4 h-4 mr-2" />
                  设置
                </DropdownMenuItem>
                {isAdmin && (
                  <>
                    <DropdownMenuSeparator />
                    <DropdownMenuItem onClick={() => navigate('/apps/admin')}>
                      <Shield className="w-4 h-4 mr-2" />
                      管理后台
                    </DropdownMenuItem>
                  </>
                )}
                <DropdownMenuSeparator />
                <DropdownMenuItem onClick={handleSignOut}>
                  <LogOut className="w-4 h-4 mr-2" />
                  退出登录
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          ) : (
            <>
              <Link
                to="/login"
                className="text-[13px] text-muted-foreground transition-colors hover:text-foreground"
              >
                登录
              </Link>
              <Link to="/register">
                <Button size="sm">注册</Button>
              </Link>
            </>
          )}
        </div>
      </div>
      {/* Dialog 走 portal 挂 body，放 header 内仅为归组 */}
      <CommandPalette open={paletteOpen} onOpenChange={setPaletteOpen} />
    </header>
  );
}
