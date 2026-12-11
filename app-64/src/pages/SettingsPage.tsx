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
import { changePassword, deleteAccountRequest } from '@/services/auth';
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
  const { user, mustChangePassword, signOut } = useAuth();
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
