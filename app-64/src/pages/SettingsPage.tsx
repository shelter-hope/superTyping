// 设置页面：纸与墨（分组行）
import { useEffect, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { useGameConfig } from '@/contexts/GameConfigContext';
import { useAuth } from '@/contexts/AuthContext';
import { Label } from '@/components/ui/label';
import { Switch } from '@/components/ui/switch';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { AlertTriangle, Volume2, VolumeX } from 'lucide-react';
import {
  beginMfaSetup,
  changePassword,
  deleteAccountRequest,
  disableMfa,
  enableMfa,
  fetchMfaStatus,
  type MfaSetup,
  type MfaStatus,
} from '@/services/auth';
import { getGameRecommend } from '@/services/game';
import { getCurrentTrainingGoal, saveCurrentTrainingGoal, updateSoundSettings } from '@/services/user';
import { getTrainingPack, type TrainingPack } from '@/services/stats';
import { buildRecommendApplication } from '@/features/game/prepare/selection';
import { useToast } from '@/hooks/use-toast';
import type { TrainingGoal, TrainingGoalPeriod } from '@/types/user';

/** 分组报头：衬线小标题 + 右侧等宽注脚；首组不画上发丝线（页头已有） */
function GroupHeading({ title, note, first = false }: { title: string; note: string; first?: boolean }) {
  return (
    <div className={`${first ? '' : 'border-t border-border pt-5'} flex items-baseline justify-between gap-4`}>
      <h2 className="font-serif text-[17px] leading-none">{title}</h2>
      <span className="label-mono text-[12px]">{note}</span>
    </div>
  );
}

const helpGroups: { title: string; items: ReactNode[] }[] = [
  {
    title: '基本操作',
    items: [
      '直接输入字符攻击怪物，首次输入自动锁定目标',
      '按 Tab 键取消当前锁定，重新选择目标',
      '按 Shift 键切换中英文输入模式',
      '按 Caps Lock 切换大小写',
    ],
  },
  {
    title: '怪物类型',
    items: [
      <>
        <strong className="font-medium text-foreground">普通型</strong>：匀速前进，1积分
      </>,
      <>
        <strong className="font-medium text-foreground">攻击型</strong>：定期生成新怪物，3积分
      </>,
      <>
        <strong className="font-medium text-foreground">回避型</strong>：30%概率规避攻击，2积分
      </>,
      <>
        <strong className="font-medium text-foreground">智慧型</strong>：吸引周围怪物聚拢，3积分
      </>,
    ],
  },
  {
    title: '游戏机制',
    items: [
      '准确率≥85%时，速度+0.2，怪物数量增加',
      '准确率≤40%时，速度-0.3，怪物数量减少',
      '系统会记录你的易错字符，优先生成针对性组合',
      '怪物会通过遗传算法进化，变得越来越难对付',
    ],
  },
];

export default function SettingsPage() {
  const { config, updateConfig } = useGameConfig();
  const { user, mustChangePassword, mfaEnrollmentRequired, signOut } = useAuth();
  const navigate = useNavigate();
  const { toast } = useToast();
  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);

  // 注销账号：密码 + 用户名双重确认，避免误触或令牌泄漏后被直接注销
  const [deletePassword, setDeletePassword] = useState('');
  const [deleteConfirm, setDeleteConfirm] = useState('');
  const [deletingAccount, setDeletingAccount] = useState(false);

  // 训练目标：周期与目标值可改，进度由后端按周期内每日统计聚合
  const [goal, setGoal] = useState<TrainingGoal | null>(null);
  const [goalLoading, setGoalLoading] = useState(true);
  const [goalSaving, setGoalSaving] = useState(false);
  const [goalPeriod, setGoalPeriod] = useState<TrainingGoalPeriod>('WEEK');
  const [goalGames, setGoalGames] = useState('5');
  const [goalAccuracy, setGoalAccuracy] = useState('95');

  const [pack, setPack] = useState<TrainingPack | null>(null);
  const [packLoading, setPackLoading] = useState(true);
  const [packStarting, setPackStarting] = useState(false);

  // 双因素认证：状态、未确认的绑定密钥、启用后仅展示一次的恢复码
  const [mfaStatus, setMfaStatus] = useState<MfaStatus | null>(null);
  const [mfaLoading, setMfaLoading] = useState(true);
  const [mfaSetup, setMfaSetup] = useState<MfaSetup | null>(null);
  const [mfaCode, setMfaCode] = useState('');
  const [mfaEnabling, setMfaEnabling] = useState(false);
  const [recoveryCodes, setRecoveryCodes] = useState<string[]>([]);
  const [mfaDisablePassword, setMfaDisablePassword] = useState('');
  const [mfaDisableCode, setMfaDisableCode] = useState('');
  const [mfaDisabling, setMfaDisabling] = useState(false);

  useEffect(() => {
    // 强制改密期间后端会拦截业务接口：跳过专项包加载，避免必然失败的请求与噪音
    if (user?.userId == null || mustChangePassword) {
      setPackLoading(false);
      return;
    }
    let active = true;
    setPackLoading(true);
    getTrainingPack(user.userId)
      .then((current) => {
        if (active) setPack(current);
      })
      .catch((error) => console.warn('加载专项训练包失败:', error))
      .finally(() => {
        if (active) setPackLoading(false);
      });
    return () => {
      active = false;
    };
  }, [user?.userId, mustChangePassword]);

  /** 读取 MFA 状态：强制改密期间后端会拦截，直接跳过避免噪音请求。 */
  async function loadMfaStatus() {
    try {
      const status = await fetchMfaStatus();
      setMfaStatus(status);
    } catch (error) {
      console.warn('加载双因素认证状态失败:', error);
    } finally {
      setMfaLoading(false);
    }
  }

  useEffect(() => {
    if (!user?.userId || mustChangePassword) {
      setMfaLoading(false);
      return;
    }
    let active = true;
    setMfaLoading(true);
    fetchMfaStatus()
      .then((status) => {
        if (active) setMfaStatus(status);
      })
      .catch((error) => console.warn('加载双因素认证状态失败:', error))
      .finally(() => {
        if (active) setMfaLoading(false);
      });
    return () => {
      active = false;
    };
  }, [user?.userId, mustChangePassword]);

  /** 应用与专项包同源的推荐配置后跳到准备页；无推荐词时仅切换模式，避免带着无效词库开局。 */
  async function handleStartPack() {
    if (!pack || packStarting) return;
    setPackStarting(true);
    try {
      const recommended = await getGameRecommend(config.gameMode);
      const application = buildRecommendApplication(config, recommended);
      updateConfig(application.patch);
      toast({ title: '已应用专项配置', description: application.description });
      navigate(
        application.selectedDictId === 'recommend'
          ? '/apps/typing/prepare?dict=recommend'
          : '/apps/typing/prepare',
      );
    } catch (error) {
      console.error('启动专项训练失败:', error);
      toast({
        title: '启动失败',
        description: error instanceof Error ? error.message : '推荐配置加载失败，请稍后重试。',
        variant: 'destructive',
      });
    } finally {
      setPackStarting(false);
    }
  }

  useEffect(() => {
    // 同上：强制改密时跳过训练目标加载，改密重登后再正常拉取
    if (mustChangePassword) {
      setGoalLoading(false);
      return;
    }
    let active = true;
    getCurrentTrainingGoal()
      .then((current) => {
        if (!active || !current) return;
        setGoal(current);
        setGoalPeriod(current.periodType);
        setGoalGames(String(current.targetGames));
        setGoalAccuracy(current.targetAccuracy == null ? '' : String(current.targetAccuracy));
      })
      .catch((error) => console.warn('加载训练目标失败:', error))
      .finally(() => {
        if (active) setGoalLoading(false);
      });
    return () => {
      active = false;
    };
  }, [mustChangePassword]);

  async function handleSaveGoal(event: React.FormEvent) {
    event.preventDefault();
    const targetGames = Number(goalGames);
    if (!Number.isInteger(targetGames) || targetGames < 1 || targetGames > 1000) {
      toast({ title: '目标对局数无效', description: '请输入 1–1000 之间的整数', variant: 'destructive' });
      return;
    }
    const accuracyText = goalAccuracy.trim();
    const targetAccuracy = accuracyText === '' ? null : Number(accuracyText);
    if (targetAccuracy != null && (!Number.isFinite(targetAccuracy) || targetAccuracy < 0 || targetAccuracy > 100)) {
      toast({ title: '目标准确率无效', description: '请输入 0–100 之间的数值，或留空不设准确率目标', variant: 'destructive' });
      return;
    }
    setGoalSaving(true);
    try {
      const saved = await saveCurrentTrainingGoal({ periodType: goalPeriod, targetGames, targetAccuracy });
      setGoal(saved);
      toast({ title: '训练目标已保存', description: saved.periodType === 'WEEK' ? '本周目标已更新' : '本月目标已更新' });
    } catch (error) {
      toast({
        title: '目标保存失败',
        description: error instanceof Error ? error.message : '请稍后重试',
        variant: 'destructive',
      });
    } finally {
      setGoalSaving(false);
    }
  }

  async function handleSoundChange(checked: boolean) {
    updateConfig({ soundEnabled: checked });
    try {
      await updateSoundSettings({ enabled: checked });
    } catch (error) {
      updateConfig({ soundEnabled: !checked });
      toast({
        title: '音效设置未保存',
        description: error instanceof Error ? error.message : '请稍后重试',
        variant: 'destructive',
      });
    }
  }

  async function handleChangePassword(event: React.FormEvent) {
    event.preventDefault();
    if (newPassword.length < 6) {
      toast({ title: '密码太短', description: '新密码至少需要 6 个字符', variant: 'destructive' });
      return;
    }
    if (newPassword !== confirmPassword) {
      toast({ title: '密码不匹配', description: '两次输入的新密码不一致', variant: 'destructive' });
      return;
    }
    setSavingPassword(true);
    try {
      await changePassword(oldPassword, newPassword, confirmPassword);
      setOldPassword('');
      setNewPassword('');
      setConfirmPassword('');
      if (mustChangePassword) {
        // 强制改密场景：旧令牌仍带「需改密」标记，必须重新登录换取无标记令牌
        toast({ title: '密码已更新', description: '请使用新密码重新登录' });
        await signOut();
        navigate('/login', { replace: true });
        return;
      }
      toast({ title: '密码已更新', description: '下次登录请使用新密码' });
    } catch (error) {
      toast({
        title: '修改失败',
        description: error instanceof Error ? error.message : '请检查当前密码',
        variant: 'destructive',
      });
    } finally {
      setSavingPassword(false);
    }
  }

  async function handleBeginMfaSetup() {
    setMfaEnabling(true);
    try {
      const setup = await beginMfaSetup();
      setMfaSetup(setup);
      setMfaCode('');
      setRecoveryCodes([]);
    } catch (error) {
      toast({
        title: '无法开始绑定',
        description: error instanceof Error ? error.message : '请稍后重试',
        variant: 'destructive',
      });
    } finally {
      setMfaEnabling(false);
    }
  }

  async function handleEnableMfa(event: React.FormEvent) {
    event.preventDefault();
    if (!/^\d{6}$/.test(mfaCode.trim())) {
      toast({ title: '验证码格式不正确', description: '请输入认证器 App 中的 6 位数字验证码', variant: 'destructive' });
      return;
    }
    setMfaEnabling(true);
    try {
      const codes = await enableMfa(mfaCode.trim());
      setRecoveryCodes(codes);
      setMfaSetup(null);
      setMfaCode('');
      void loadMfaStatus();
      toast({ title: '双因素认证已启用', description: '请立即保存下方恢复码。' });
      if (mfaEnrollmentRequired) {
        // 旧 access token 仍带「需绑定」声明，后端会继续拦截业务接口，必须重新登录换发令牌
        toast({ title: '请重新登录', description: '启用成功，请使用密码和验证码重新登录。' });
        await signOut();
        navigate('/login', { replace: true });
      }
    } catch (error) {
      toast({
        title: '启用失败',
        description: error instanceof Error ? error.message : '请检查验证码后重试',
        variant: 'destructive',
      });
    } finally {
      setMfaEnabling(false);
    }
  }

  async function handleDisableMfa(event: React.FormEvent) {
    event.preventDefault();
    if (!mfaDisablePassword) {
      toast({ title: '请输入密码', description: '停用双因素认证前需要验证当前密码', variant: 'destructive' });
      return;
    }
    if (!mfaDisableCode.trim()) {
      toast({ title: '请输入验证码', description: '请输入当前验证码或一次性恢复码', variant: 'destructive' });
      return;
    }
    setMfaDisabling(true);
    try {
      await disableMfa(mfaDisablePassword, mfaDisableCode.trim());
      setMfaDisablePassword('');
      setMfaDisableCode('');
      setRecoveryCodes([]);
      void loadMfaStatus();
      toast({ title: '双因素认证已停用', description: '后续登录只需密码。' });
    } catch (error) {
      toast({
        title: '停用失败',
        description: error instanceof Error ? error.message : '请检查密码与验证码',
        variant: 'destructive',
      });
    } finally {
      setMfaDisabling(false);
    }
  }

  /** 复制密钥/恢复码：浏览器禁用剪贴板时给出明确提示，避免用户以为已复制。 */
  async function copyMfaValue(value: string, label: string) {
    try {
      await navigator.clipboard.writeText(value);
      toast({ title: `${label}已复制` });
    } catch {
      toast({ title: '复制失败', description: '请手动选择文本复制', variant: 'destructive' });
    }
  }

  async function handleDeleteAccount(event: React.FormEvent) {
    event.preventDefault();
    if (!user?.username) return;
    if (deleteConfirm.trim() !== user.username) {
      toast({ title: '确认用户名不一致', description: '请输入当前用户名以确认注销', variant: 'destructive' });
      return;
    }
    if (!deletePassword) {
      toast({ title: '请输入密码', description: '注销前需要验证当前密码', variant: 'destructive' });
      return;
    }
    setDeletingAccount(true);
    try {
      await deleteAccountRequest(deletePassword, deleteConfirm.trim());
      toast({ title: '账号已注销', description: '个人数据已删除，即将返回登录页。' });
      try {
        await signOut();
      } catch {
        // 令牌已被账号级吊销，登出请求可能 401；本地状态已由 signOut 的 finally 清理
      }
      navigate('/login', { replace: true });
    } catch (error) {
      toast({
        title: '注销失败',
        description: error instanceof Error ? error.message : '请稍后重试',
        variant: 'destructive',
      });
    } finally {
      setDeletingAccount(false);
    }
  }

  return (
    <PageBody>
      <div className="max-w-3xl">
        <PageHeader
          eyebrow="设置 · SETTINGS"
          title="设置"
          description="配置游戏选项：音效开关、账户密码与操作说明。"
        />

        {mustChangePassword ? (
          <div className="mt-6 border border-accent/40 bg-accent/5 px-4 py-3 text-[13px] leading-[1.8]">
            当前账号仍在使用初始默认密码。请先在下方「修改密码」中设置新密码；更新成功后会自动退出并跳转登录页，请用新密码重新登录。
          </div>
        ) : null}

        <div className="mt-8 space-y-10">
          {/* 音效 */}
          <section>
            <GroupHeading title="音效" note="sound" first />

            <div className="mt-2 divide-y divide-border border-y border-border">
              <div className="flex items-center justify-between gap-6 py-4">
                <div className="min-w-0">
                  <Label htmlFor="sound" className="flex cursor-pointer items-center gap-2 text-[13px]">
                    {config.soundEnabled ? (
                      <Volume2 className="h-4 w-4 text-accent" />
                    ) : (
                      <VolumeX className="h-4 w-4 text-muted-foreground" />
                    )}
                    游戏音效
                  </Label>
                  <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">
                    控制击键、命中与结算提示音；关闭后不影响成绩记录。
                  </p>
                </div>
                <Switch
                  id="sound"
                  checked={config.soundEnabled}
                  onCheckedChange={(checked) => void handleSoundChange(checked)}
                />
              </div>
            </div>
          </section>

          {/* 训练目标 */}
          <section>
            <GroupHeading title="训练目标" note="goal · weekly / monthly" />

            <div className="mt-2 divide-y divide-border border-y border-border">
              {goalLoading ? (
                <p className="py-4 text-[12px] leading-[1.7] text-muted-foreground">读取当前目标中…</p>
              ) : goal ? (
                <div className="py-4">
                  <div className="flex flex-wrap items-baseline justify-between gap-2">
                    <span className="label-mono text-[12px]">
                      {goal.periodType === 'WEEK' ? '本周目标' : '本月目标'} · {goal.startDate} 至 {goal.endDate}
                    </span>
                    <span className="mono-num text-[12px] text-muted-foreground">剩余 {goal.daysLeft} 天</span>
                  </div>

                  <div className="mt-3 flex flex-wrap items-baseline gap-x-2 gap-y-1">
                    <span className="mono-num text-[26px] leading-none">{goal.gamesDone}</span>
                    <span className="mono-num text-[13px] text-muted-foreground">/ {goal.targetGames} 局</span>
                    {goal.accuracy != null ? (
                      <span className="mono-num ml-auto text-[12px] text-muted-foreground">
                        平均准确率 {goal.accuracy.toFixed(1)}%
                        {goal.targetAccuracy != null ? ` · 目标 ${goal.targetAccuracy}%` : ''}
                      </span>
                    ) : null}
                  </div>

                  <div className="mt-3 h-1 w-full bg-muted">
                    <div
                      className={`h-full ${goal.achieved ? 'bg-success' : 'bg-accent'}`}
                      style={{ width: `${goal.gamesProgressPercent}%` }}
                    />
                  </div>

                  <p className="mt-3 text-[12px] leading-[1.7] text-muted-foreground">
                    {goal.achieved
                      ? '本周期目标已达成，可以适当上调目标继续保持。'
                      : goal.accuracyAchieved === false && goal.accuracy != null && goal.targetAccuracy != null
                        ? `还差 ${Math.max(0, goal.targetGames - goal.gamesDone)} 局，准确率距目标还差 ${(goal.targetAccuracy - goal.accuracy).toFixed(1)} 个百分点。`
                        : `已完成 ${goal.gamesProgressPercent}%，还差 ${Math.max(0, goal.targetGames - goal.gamesDone)} 局。`}
                  </p>
                </div>
              ) : (
                <p className="py-4 text-[12px] leading-[1.7] text-muted-foreground">
                  还没有当前周期目标：设一个周目标或月目标，训练进度会按每日统计自动汇总。
                </p>
              )}

              <form className="py-4" onSubmit={(event) => void handleSaveGoal(event)}>
                <div className="grid gap-4 sm:grid-cols-3">
                  <div className="min-w-0">
                    <Label htmlFor="goal-period" className="cursor-pointer text-[13px]">
                      周期
                    </Label>
                    <Select value={goalPeriod} onValueChange={(value) => setGoalPeriod(value as TrainingGoalPeriod)}>
                      <SelectTrigger id="goal-period" className="mt-2">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="WEEK">自然周（周一至周日）</SelectItem>
                        <SelectItem value="MONTH">自然月</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="min-w-0">
                    <Label htmlFor="goal-games" className="cursor-pointer text-[13px]">
                      目标对局数
                    </Label>
                    <Input
                      id="goal-games"
                      type="number"
                      min={1}
                      max={1000}
                      value={goalGames}
                      onChange={(event) => setGoalGames(event.target.value)}
                      className="mt-2"
                    />
                  </div>
                  <div className="min-w-0">
                    <Label htmlFor="goal-accuracy" className="cursor-pointer text-[13px]">
                      目标准确率（%）
                    </Label>
                    <Input
                      id="goal-accuracy"
                      type="number"
                      min={0}
                      max={100}
                      step="0.1"
                      placeholder="留空不设"
                      value={goalAccuracy}
                      onChange={(event) => setGoalAccuracy(event.target.value)}
                      className="mt-2"
                    />
                  </div>
                </div>

                <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                  <span className="text-[12px] leading-[1.7] text-muted-foreground">
                    同一周期重复保存只更新目标值；切换周期会归档旧目标。
                  </span>
                  <Button type="submit" disabled={goalSaving || goalLoading}>
                    {goalSaving ? '保存中…' : '保存目标'}
                  </Button>
                </div>
              </form>
            </div>
          </section>

          {/* 专项训练包 */}
          <section>
            <GroupHeading title="专项训练包" note="pack · 3 sessions" />

            {packLoading ? (
              <p className="py-4 text-[12px] text-muted-foreground">正在根据近期数据生成…</p>
            ) : pack ? (
              <div className="py-4">
                <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                  <div className="flex flex-wrap items-baseline gap-x-3">
                    <h3 className="font-serif text-[15px] leading-none">{pack.title}</h3>
                    <span className="label-mono text-[11px]">
                      {pack.goalType} · {pack.targetGames} 局
                    </span>
                  </div>
                  {pack.focusChars && pack.focusChars.length > 0 ? (
                    <span className="label-mono text-[12px] text-muted-foreground">
                      重点字符 {pack.focusChars.join(' · ')}
                    </span>
                  ) : null}
                </div>

                <p className="mt-2 text-[12px] leading-[1.8] text-muted-foreground">{pack.summary}</p>

                <ol className="mt-3 divide-y divide-border border-y border-border">
                  {(pack.sessions ?? []).map((session) => (
                    <li key={session.index} className="flex gap-4 py-3">
                      <span className="mono-num w-6 shrink-0 text-[12px] text-muted-foreground">
                        {String(session.index).padStart(2, '0')}
                      </span>
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
                          <span className="text-[13px]">{session.title}</span>
                          <span className="label-mono text-[11px] text-muted-foreground">
                            {session.targetGames} 局 · 目标 {session.targetAccuracy?.toFixed(1)}%
                          </span>
                        </div>
                        <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">
                          {session.description}
                        </p>
                      </div>
                    </li>
                  ))}
                </ol>

                <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
                  <span className="text-[12px] leading-[1.7] text-muted-foreground">
                    按最近 20 局与易错字符生成，数据变化后目标会自动调整。
                  </span>
                  <Button type="button" onClick={() => void handleStartPack()} disabled={packStarting}>
                    {packStarting ? '准备中…' : '开始专项训练'}
                  </Button>
                </div>
              </div>
            ) : (
              <p className="py-4 text-[12px] leading-[1.7] text-muted-foreground">
                暂无法生成专项训练包，请稍后刷新或先完成一局训练。
              </p>
            )}
          </section>

          {/* 修改密码 */}
          <section>
            <GroupHeading title="修改密码" note="security" />

            <form className="mt-2" onSubmit={(event) => void handleChangePassword(event)}>
              <div className="divide-y divide-border border-y border-border">
                <div className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-8">
                  <div className="min-w-0">
                    <Label htmlFor="old-password" className="cursor-pointer text-[13px]">
                      当前密码
                    </Label>
                    <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">用于验证身份。</p>
                  </div>
                  <Input
                    id="old-password"
                    type="password"
                    value={oldPassword}
                    onChange={(event) => setOldPassword(event.target.value)}
                    autoComplete="current-password"
                    className="w-full sm:max-w-[17rem]"
                  />
                </div>

                <div className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-8">
                  <div className="min-w-0">
                    <Label htmlFor="new-password" className="cursor-pointer text-[13px]">
                      新密码
                    </Label>
                    <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">至少 6 个字符。</p>
                  </div>
                  <Input
                    id="new-password"
                    type="password"
                    value={newPassword}
                    onChange={(event) => setNewPassword(event.target.value)}
                    autoComplete="new-password"
                    className="w-full sm:max-w-[17rem]"
                  />
                </div>

                <div className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between sm:gap-8">
                  <div className="min-w-0">
                    <Label htmlFor="confirm-password" className="cursor-pointer text-[13px]">
                      确认新密码
                    </Label>
                    <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">
                      再输入一次，避免手误。
                    </p>
                  </div>
                  <Input
                    id="confirm-password"
                    type="password"
                    value={confirmPassword}
                    onChange={(event) => setConfirmPassword(event.target.value)}
                    autoComplete="new-password"
                    className="w-full sm:max-w-[17rem]"
                  />
                </div>
              </div>

              <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                <span className="text-[12px] leading-[1.7] text-muted-foreground">
                  更新后需用新密码重新登录。
                </span>
                <Button
                  type="submit"
                  disabled={savingPassword || !oldPassword || !newPassword || !confirmPassword}
                >
                  {savingPassword ? '保存中…' : '更新密码'}
                </Button>
              </div>
            </form>
          </section>

          {/* 双因素认证 */}
          <section>
            <GroupHeading title="双因素认证" note="mfa · totp" />

            {mfaStatus?.required && !mfaStatus.enabled ? (
              <div className="mt-4 border border-accent/40 bg-accent/5 px-4 py-3 text-[13px] leading-[1.8]">
                当前角色要求启用双因素认证。完成绑定后需要重新登录，此后每次登录都需输入认证器验证码。
              </div>
            ) : null}

            <div className="mt-2 divide-y divide-border border-y border-border">
              <div className="flex flex-wrap items-center justify-between gap-4 py-4">
                <div className="min-w-0">
                  <p className="text-[13px]">认证器 App（TOTP）</p>
                  <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">
                    使用任意支持 TOTP 的认证器（如 Google Authenticator、1Password）生成动态验证码。
                  </p>
                  <p className="label-mono mt-2 text-[11px] text-muted-foreground">
                    {mfaLoading
                      ? '读取状态中…'
                      : mfaStatus?.enabled
                        ? `已启用 · 恢复码剩余 ${mfaStatus.recoveryCodesRemaining}`
                        : '未启用'}
                  </p>
                </div>
                {!mfaLoading && !mfaStatus?.enabled && !mfaSetup ? (
                  <Button type="button" onClick={() => void handleBeginMfaSetup()} disabled={mfaEnabling || mustChangePassword}>
                    {mfaEnabling ? '生成中…' : '开始绑定'}
                  </Button>
                ) : null}
                {mfaSetup ? (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => {
                      setMfaSetup(null);
                      setMfaCode('');
                    }}
                  >
                    取消绑定
                  </Button>
                ) : null}
              </div>

              {mfaSetup ? (
                <form className="py-4" onSubmit={(event) => void handleEnableMfa(event)}>
                  <p className="text-[12px] leading-[1.8] text-muted-foreground">
                    1. 在认证器中手动添加以下密钥（Base32），或复制绑定链接后手动导入：
                  </p>
                  <div className="mt-3 flex flex-wrap items-center gap-2">
                    <code className="mono-num min-w-0 flex-1 break-all border border-border bg-muted/40 px-3 py-2 text-[12.5px]">
                      {mfaSetup.secret}
                    </code>
                    <Button type="button" variant="outline" size="sm" onClick={() => void copyMfaValue(mfaSetup.secret, '密钥')}>
                      复制密钥
                    </Button>
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-2">
                    <code className="mono-num min-w-0 flex-1 truncate border border-border bg-muted/40 px-3 py-2 text-[11.5px] text-muted-foreground">
                      {mfaSetup.otpauthUri}
                    </code>
                    <Button type="button" variant="outline" size="sm" onClick={() => void copyMfaValue(mfaSetup.otpauthUri, '绑定链接')}>
                      复制链接
                    </Button>
                  </div>

                  <div className="mt-4 grid gap-4 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end">
                    <div className="min-w-0 max-w-xs">
                      <Label htmlFor="mfa-enable-code" className="cursor-pointer text-[13px]">
                        2. 输入认证器当前验证码
                      </Label>
                      <Input
                        id="mfa-enable-code"
                        inputMode="numeric"
                        maxLength={6}
                        placeholder="6 位数字"
                        value={mfaCode}
                        onChange={(event) => setMfaCode(event.target.value)}
                        autoComplete="one-time-code"
                        className="mt-2"
                      />
                    </div>
                    <Button type="submit" disabled={mfaEnabling || !mfaCode.trim()}>
                      {mfaEnabling ? '启用中…' : '确认启用'}
                    </Button>
                  </div>
                  <p className="mt-3 text-[12px] leading-[1.7] text-muted-foreground">
                    密钥仅本次展示；启用成功后请立即保存恢复码，用于设备丢失时登录。
                  </p>
                </form>
              ) : null}

              {recoveryCodes.length > 0 ? (
                <div className="py-4">
                  <p className="text-[13px] text-foreground">恢复码（仅显示一次）</p>
                  <p className="mt-1 text-[12px] leading-[1.7] text-muted-foreground">
                    每个恢复码只能使用一次。请离线保存，不要截图发到聊天工具。
                  </p>
                  <ul className="mono-num mt-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
                    {recoveryCodes.map((code) => (
                      <li key={code} className="border border-border bg-muted/40 px-2 py-1.5 text-[12px]">
                        {code}
                      </li>
                    ))}
                  </ul>
                  <div className="mt-3 flex flex-wrap items-center gap-3">
                    <Button type="button" variant="outline" size="sm" onClick={() => void copyMfaValue(recoveryCodes.join('\n'), '恢复码')}>
                      复制全部
                    </Button>
                    <Button type="button" size="sm" onClick={() => setRecoveryCodes([])}>
                      我已保存
                    </Button>
                  </div>
                </div>
              ) : null}

              {mfaStatus?.enabled && recoveryCodes.length === 0 ? (
                <form className="py-4" onSubmit={(event) => void handleDisableMfa(event)}>
                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="min-w-0">
                      <Label htmlFor="mfa-disable-password" className="cursor-pointer text-[13px]">
                        当前密码
                      </Label>
                      <Input
                        id="mfa-disable-password"
                        type="password"
                        value={mfaDisablePassword}
                        onChange={(event) => setMfaDisablePassword(event.target.value)}
                        autoComplete="current-password"
                        className="mt-2"
                      />
                    </div>
                    <div className="min-w-0">
                      <Label htmlFor="mfa-disable-code" className="cursor-pointer text-[13px]">
                        验证码或恢复码
                      </Label>
                      <Input
                        id="mfa-disable-code"
                        value={mfaDisableCode}
                        onChange={(event) => setMfaDisableCode(event.target.value)}
                        placeholder="6 位验证码 / 一次性恢复码"
                        autoComplete="one-time-code"
                        className="mt-2"
                      />
                    </div>
                  </div>
                  <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                    <span className="text-[12px] leading-[1.7] text-muted-foreground">
                      {mfaStatus.required
                        ? '当前角色要求启用双因素认证，不能停用。'
                        : '停用后登录只需密码；恢复码同时失效。'}
                    </span>
                    <Button
                      type="submit"
                      variant="outline"
                      disabled={mfaDisabling || mfaStatus.required || !mfaDisablePassword || !mfaDisableCode.trim()}
                    >
                      {mfaDisabling ? '停用中…' : '停用双因素认证'}
                    </Button>
                  </div>
                </form>
              ) : null}
            </div>
          </section>

          {/* 注销账号 */}
          <section>
            <GroupHeading title="注销账号" note="danger zone" />

            <div className="mt-2 border-y border-border">
              <div className="flex gap-3 py-4">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-destructive" />
                <div className="min-w-0 text-[12px] leading-[1.8] text-muted-foreground">
                  <p className="text-foreground">此操作不可撤销。</p>
                  <p>
                    注销后将删除对局记录、学习统计、训练目标、好友关系、聊天内容、AI 会话与自定义词库；
                    后台审计日志仅脱敏保留操作记录。所有设备上的登录状态会立即失效。
                  </p>
                </div>
              </div>

              <form className="border-t border-border py-4" onSubmit={(event) => void handleDeleteAccount(event)}>
                <div className="grid gap-4 sm:grid-cols-2">
                  <div className="min-w-0">
                    <Label htmlFor="delete-password" className="cursor-pointer text-[13px]">
                      当前密码
                    </Label>
                    <Input
                      id="delete-password"
                      type="password"
                      value={deletePassword}
                      onChange={(event) => setDeletePassword(event.target.value)}
                      autoComplete="current-password"
                      className="mt-2"
                    />
                  </div>
                  <div className="min-w-0">
                    <Label htmlFor="delete-confirm" className="cursor-pointer text-[13px]">
                      输入用户名确认
                    </Label>
                    <Input
                      id="delete-confirm"
                      value={deleteConfirm}
                      onChange={(event) => setDeleteConfirm(event.target.value)}
                      placeholder={user?.username ?? ''}
                      autoComplete="off"
                      className="mt-2"
                    />
                  </div>
                </div>

                <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                  <span className="text-[12px] leading-[1.7] text-muted-foreground">
                    需同时填写密码与用户名，缺一不可。
                  </span>
                  <Button
                    type="submit"
                    variant="destructive"
                    disabled={deletingAccount || !deletePassword || deleteConfirm.trim() !== (user?.username ?? '')}
                  >
                    {deletingAccount ? '注销中…' : '永久注销账号'}
                  </Button>
                </div>
              </form>
            </div>
          </section>

          {/* 帮助中心 */}
          <section>
            <GroupHeading title="帮助中心" note="help" />

            {helpGroups.map((group) => (
              <div key={group.title} className="mt-5">
                <h3 className="label-mono text-[12px]">{group.title}</h3>
                <ul className="mt-2 divide-y divide-border border-y border-border">
                  {group.items.map((item, index) => (
                    <li
                      key={`${group.title}-${index}`}
                      className="flex gap-4 py-2.5 text-[13px] leading-[1.85] text-muted-foreground"
                    >
                      <span className="label-mono shrink-0 pt-1 text-[12px] opacity-60">
                        {String(index + 1).padStart(2, '0')}
                      </span>
                      <span className="min-w-0">{item}</span>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </section>
        </div>
      </div>
    </PageBody>
  );
}
