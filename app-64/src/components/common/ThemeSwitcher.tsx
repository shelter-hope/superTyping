/**
 * 顶栏主题切换器：下拉选择整套界面风格（纸与墨 / 蓝图）。
 * 只调用 theme 模块，不关心具体令牌；新增主题无需改这里。
 */
import { Check, Palette } from 'lucide-react';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { THEMES, useTheme } from '@/features/theme/themes';

export default function ThemeSwitcher() {
  const [theme, setTheme] = useTheme();

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <button
          type="button"
          aria-label="切换界面主题"
          className="flex h-9 items-center gap-2 border border-border px-2 text-muted-foreground transition-colors hover:border-accent hover:text-foreground"
        >
          <Palette className="size-4" />
          <span className="label-mono hidden text-[12px] lg:inline">
            {THEMES.find((item) => item.id === theme)?.name ?? '主题'}
          </span>
        </button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-56">
        {THEMES.map((item) => (
          <DropdownMenuItem
            key={item.id}
            onClick={() => setTheme(item.id)}
            className="flex items-start gap-2"
          >
            <span className="mt-0.5 flex size-3.5 shrink-0 items-center justify-center">
              {theme === item.id && <Check className="size-3.5" />}
            </span>
            <span className="flex flex-col">
              <span className="text-[13px]">{item.name}</span>
              <span className="text-[12px] text-muted-foreground">{item.hint}</span>
            </span>
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
