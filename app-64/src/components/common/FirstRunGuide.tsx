import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/contexts/AuthContext';
import { getUserStats } from '@/services/user';

const DISMISS_KEY = 'keydom:onboarding:dismissed';

/**
 * 首次使用引导：仅对已登录且历史为 0 局的账号展示 3 步闭环。
 * 引导状态只存本地（跳过即不再提示）；不阻塞页面，不发起额外写请求。
 */
export default function FirstRunGuide() {
  const { user } = useAuth();
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    if (!user?.userId) {
      setVisible(false);
      return;
    }
    if (localStorage.getItem(DISMISS_KEY) === '1') {
      setVisible(false);
      return;
    }
    let cancelled = false;
    void getUserStats(user.userId)
      .then((stats) => {
        if (cancelled) return;
        if ((stats?.totalGames ?? 0) > 0) {
          // 老用户不再提示，同时落本地标记，避免每次进首页重复请求
          localStorage.setItem(DISMISS_KEY, '1');
          setVisible(false);
        } else {
          setVisible(true);
        }
      })
      .catch(() => {
        if (!cancelled) setVisible(false);
      });
    return () => {
      cancelled = true;
    };
  }, [user?.userId]);

  if (!visible) return null;

  const dismiss = () => {
    localStorage.setItem(DISMISS_KEY, '1');
    setVisible(false);
  };

  const steps = [
    { index: '01', title: '选模式', desc: '从「准备」页挑一种训练方式，默认无尽适应即可。', href: '/apps/typing/prepare' },
    { index: '02', title: '打一局', desc: '锁定字符后直接敲键盘，Tab 可换目标，敲完整局。', href: '/apps/typing/prepare' },
    { index: '03', title: '看复盘', desc: '结算后到「趋势」看错字与速度，下一局会自动变难或变易。', href: '/apps/typing/trends' },
  ];

  return (
    <section aria-label="新手引导" className="container mt-10">
      <div className="border border-border bg-card/60">
        <div className="flex items-center justify-between border-b border-border px-5 py-3">
          <span className="label-mono text-[12px]">新手引导 · FIRST RUN</span>
          <button
            type="button"
            onClick={dismiss}
            className="label-mono flex items-center gap-1 text-[12px] text-muted-foreground transition-colors hover:text-foreground"
            aria-label="跳过新手引导"
          >
            跳过
            <X className="h-3.5 w-3.5" aria-hidden />
          </button>
        </div>
        <ol className="grid gap-0 divide-y divide-border md:grid-cols-3 md:divide-x md:divide-y-0">
          {steps.map((step) => (
            <li key={step.index} className="px-5 py-5">
              <div className="flex items-baseline gap-3">
                <span className="label-mono text-[12px] text-accent">{step.index}</span>
                <span className="display-serif text-[16px]">{step.title}</span>
              </div>
              <p className="mt-2 text-[12.5px] leading-[1.8] text-muted-foreground">{step.desc}</p>
            </li>
          ))}
        </ol>
        <div className="flex flex-wrap items-center gap-3 border-t border-border px-5 py-4">
          <Button size="sm" asChild>
            <Link to="/apps/typing/prepare">
              开始首局
              <ArrowRight className="h-4 w-4" />
            </Link>
          </Button>
          <span className="text-[12px] text-muted-foreground">完成后这里会自动消失，不再打扰。</span>
        </div>
      </div>
    </section>
  );
}
