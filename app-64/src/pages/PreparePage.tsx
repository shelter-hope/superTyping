// 准备页面 - 游戏配置（页面只做装配：模式 / 字符 / 词库 / 推荐 / 开局）
import { useState } from 'react';
import { useNavigate, Link, useSearchParams } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { useGameConfig } from '@/contexts/GameConfigContext';
import { getGameRecommend } from '@/services/game';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Switch } from '@/components/ui/switch';
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import GameTutorial from '@/components/game/GameTutorial';
import { PageHeader, PageBody } from '@/components/common/PageHeader';
import { useToast } from '@/hooks/use-toast';
import { PREPARE_MODES } from '@/features/game/prepare/modes';
import { GLYPH_OPTIONS, countSelectedGlyphs } from '@/features/game/prepare/glyphs';
import { useCharTypePreference } from '@/features/game/prepare/useCharTypePreference';
import { usePrepareDictionaries } from '@/features/game/prepare/usePrepareDictionaries';
import { buildRecommendApplication, resolveStartConfig } from '@/features/game/prepare/selection';

export default function PreparePage() {
  const { user } = useAuth();
  const { config, updateConfig } = useGameConfig();
  const navigate = useNavigate();
  const { toast } = useToast();
  const { dictionaries, systemDictionaries } = usePrepareDictionaries(user?.userId);
  // 专项训练包跳转时带 ?dict=recommend：确保推荐词库被选中，用户只需确认开局
  const [searchParams] = useSearchParams();
  const [selectedDictId, setSelectedDictId] = useState<string>(
    searchParams.get('dict') === 'recommend' ? 'recommend' : '',
  );
  const [selectedSystemDictId, setSelectedSystemDictId] = useState<string>('');
  const [recommendLoading, setRecommendLoading] = useState(false);
  const { loadCharTypesForMode, persistCharTypes } = useCharTypePreference(
    user?.userId,
    config,
    updateConfig,
    toast,
  );

  async function handleRecommend() {
    if (!user) return;
    setRecommendLoading(true);
    try {
      const res = await getGameRecommend(config.gameMode);
      const application = buildRecommendApplication(config, res);
      updateConfig(application.patch);
      if (application.selectedDictId !== undefined) setSelectedDictId(application.selectedDictId);
      if (application.selectedSystemDictId !== undefined) {
        setSelectedSystemDictId(application.selectedSystemDictId);
      }
      toast({ title: '已应用推荐配置', description: application.description });
    } catch (e) {
      console.error('获取推荐配置失败:', e);
      toast({
        title: '获取推荐失败',
        description: e instanceof Error ? e.message : '请稍后重试',
        variant: 'destructive',
      });
    } finally {
      setRecommendLoading(false);
    }
  }

  function handleStartGame() {
    const resolution = resolveStartConfig(config, dictionaries, selectedDictId, selectedSystemDictId);
    if (resolution.error) {
      toast({ ...resolution.error, variant: 'destructive' });
      return;
    }
    if (resolution.patch) {
      updateConfig(resolution.patch);
    }
    navigate('/apps/typing/game');
  }

  const currentMode = PREPARE_MODES.find((m) => m.value === config.gameMode) ?? PREPARE_MODES[0];
  const glyphCount = countSelectedGlyphs(config);
  const selectedDictName =
    selectedDictId === 'recommend'
      ? `推荐词（${config.customDictionary?.length ?? 0} 词）`
      : dictionaries.find((dict) => String(dict.dictId) === selectedDictId)?.name ??
        (selectedSystemDictId
          ? systemDictionaries.find((dict) => String(dict.dictId) === selectedSystemDictId)?.name ?? '—'
          : '—');

  return (
    <PageBody>
      <PageHeader
        eyebrow="对局 · PREPARATION"
        title="配置这一局"
        description="模式决定字从哪里来，字符类型决定字长什么样。难度不用你选——它每轮跟着你的失误走。"
        actions={
          <>
            <GameTutorial />
            <Button variant="outline" size="sm" onClick={handleRecommend} disabled={recommendLoading}>
              {recommendLoading ? '分析中…' : '根据我的数据推荐'}
            </Button>
          </>
        }
      />

      <div className="mt-10 grid gap-x-10 gap-y-10 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="space-y-12">
          {/* 01 模式 */}
          <section>
            <div className="flex items-baseline justify-between border-b border-border pb-2">
              <span className="label-mono">01 · 模式 / MODE</span>
              <span className="label-mono text-muted-foreground">{currentMode.en}</span>
            </div>

            <RadioGroup
              value={config.gameMode}
              onValueChange={(value) => {
                const mode = value as 'endless' | 'dictionary' | 'limit';
                updateConfig({ gameMode: mode });
                // 仅在模式切换时请求一次对应模式的字符类型配置
                void loadCharTypesForMode(mode);
              }}
              className="mt-1"
            >
              {PREPARE_MODES.map((mode) => {
                const active = config.gameMode === mode.value;
                return (
                  <div key={mode.value} className="border-b border-border">
                    <div className="flex items-start gap-4 py-4">
                      <RadioGroupItem value={mode.value} id={`mode-${mode.value}`} className="mt-[5px]" />
                      <Label htmlFor={`mode-${mode.value}`} className="cursor-pointer flex-1">
                        <div className="flex flex-wrap items-baseline gap-x-3">
                          <span className="font-serif text-xl leading-none">{mode.title}</span>
                          <span className="label-mono text-muted-foreground">{mode.en}</span>
                        </div>
                        <p className="mt-2 max-w-[46ch] text-[13px] leading-6 text-muted-foreground">
                          {mode.desc}
                        </p>
                      </Label>
                      <span className={`mt-1 text-[12px] ${active ? 'text-accent' : 'text-transparent'}`}>
                        ●
                      </span>
                    </div>

                    {/* 模式内配置：贴着被选中的那一行往下长 */}
                    {config.gameMode === 'limit' && mode.value === 'limit' ? (
                      <div className="flex flex-wrap items-center gap-4 pb-5 pl-8">
                        <span className="label-mono text-muted-foreground">时长</span>
                        <Select
                          value={String(config.timeLimitSeconds || 60)}
                          onValueChange={(value) => updateConfig({ timeLimitSeconds: Number(value) })}
                        >
                          <SelectTrigger id="time-limit" className="h-9 w-[220px]">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="30">30 秒 · 快速挑战</SelectItem>
                            <SelectItem value="60">60 秒 · 标准</SelectItem>
                            <SelectItem value="120">120 秒 · 长局</SelectItem>
                            <SelectItem value="180">180 秒 · 马拉松</SelectItem>
                          </SelectContent>
                        </Select>
                      </div>
                    ) : null}

                    {config.gameMode === 'dictionary' && mode.value === 'dictionary' ? (
                      <div className="space-y-4 pb-6 pl-8">
                        {selectedDictId === 'recommend' && config.customDictionary && config.customDictionary.length > 0 ? (
                          <p className="text-[13px] text-accent">
                            已应用推荐词库（{config.customDictionary.length} 个词），可直接开打。
                          </p>
                        ) : null}

                        {dictionaries.length === 0 && selectedDictId !== 'recommend' ? (
                          <div className="border border-border p-4">
                            <p className="label-mono text-muted-foreground">
                              {systemDictionaries.length > 0 ? '暂无自定义词库，可改用系统词库' : '暂无自定义词库'}
                            </p>
                            <Link to="/apps/typing/dictionary" className="mt-3 inline-block">
                              <Button variant="outline" size="sm">
                                前往上传词库 →
                              </Button>
                            </Link>
                          </div>
                        ) : null}

                        {dictionaries.length > 0 || selectedDictId === 'recommend' ? (
                          <div className="flex flex-wrap items-center gap-4">
                            <span className="label-mono text-muted-foreground">自定义</span>
                            <Select value={selectedDictId} onValueChange={setSelectedDictId}>
                              <SelectTrigger id="dictionary-select" className="h-9 w-[260px]">
                                <SelectValue placeholder="请选择一个词库" />
                              </SelectTrigger>
                              <SelectContent>
                                {config.customDictionary && config.customDictionary.length > 0 ? (
                                  <SelectItem value="recommend">
                                    推荐词库（{config.customDictionary.length} 词）
                                  </SelectItem>
                                ) : null}
                                {dictionaries.map((dict) => (
                                  <SelectItem key={dict.dictId} value={String(dict.dictId)}>
                                    {dict.name}（{dict.wordCount} 词）
                                  </SelectItem>
                                ))}
                              </SelectContent>
                            </Select>
                          </div>
                        ) : null}

                        {systemDictionaries.length > 0 ? (
                          <div className="flex flex-wrap items-center gap-4">
                            <span className="label-mono text-muted-foreground">系统库</span>
                            <Select
                              value={selectedSystemDictId || 'none'}
                              onValueChange={(value) => setSelectedSystemDictId(value === 'none' ? '' : value)}
                            >
                              <SelectTrigger id="system-dictionary-select" className="h-9 w-[260px]">
                                <SelectValue placeholder="不使用系统词库" />
                              </SelectTrigger>
                              <SelectContent>
                                <SelectItem value="none">不使用系统词库</SelectItem>
                                {systemDictionaries.map((dict) => (
                                  <SelectItem key={dict.dictId} value={String(dict.dictId)}>
                                    {dict.name}（{dict.wordCount} 词）
                                  </SelectItem>
                                ))}
                              </SelectContent>
                            </Select>
                          </div>
                        ) : null}

                        <Link to="/apps/typing/dictionary" className="inline-block">
                          <Button variant="ghost" size="sm">
                            管理词库 →
                          </Button>
                        </Link>
                      </div>
                    ) : null}
                  </div>
                );
              })}
            </RadioGroup>
          </section>

          {/* 02 字符 */}
          <section>
            <div className="flex items-baseline justify-between border-b border-border pb-2">
              <span className="label-mono">02 · 字符 / GLYPHS</span>
              <span className="label-mono text-muted-foreground">已选 {glyphCount} / {GLYPH_OPTIONS.length}</span>
            </div>

            <div>
              {GLYPH_OPTIONS.map((glyph) => (
                <div
                  key={glyph.key}
                  className="flex items-center justify-between gap-4 border-b border-border py-3"
                >
                  <div className="flex min-w-0 items-baseline gap-4">
                    <Label htmlFor={glyph.key} className="cursor-pointer text-[13px]">
                      {glyph.label}
                    </Label>
                    <span className="mono-num truncate text-[12px] text-muted-foreground">{glyph.sample}</span>
                  </div>
                  <Switch
                    id={glyph.key}
                    checked={config[glyph.key]}
                    onCheckedChange={(checked) => {
                      const next = { ...config, [glyph.key]: checked };
                      updateConfig({ [glyph.key]: checked });
                      void persistCharTypes(next);
                    }}
                  />
                </div>
              ))}
            </div>
            <p className="mt-3 text-[12px] leading-5 text-muted-foreground">
              每局结算都会记录每个键的失误，下一局的字序列由这些记录生成——关掉某类字符，它就不会出现在序列里。
            </p>
          </section>
        </div>

        {/* 右侧摘要 */}
        <aside className="lg:sticky lg:top-24 lg:self-start">
          <div className="border border-border bg-card">
            <div className="flex items-center justify-between border-b border-border px-5 py-3">
              <span className="label-mono">摘要 / SUMMARY</span>
              <span className="label-mono text-muted-foreground">{currentMode.en}</span>
            </div>

            <dl className="divide-y divide-border">
              <div className="px-5 py-4">
                <dt className="label-mono text-muted-foreground">模式</dt>
                <dd className="mt-1.5 font-serif text-xl leading-none">{currentMode.title}</dd>
              </div>
              <div className="px-5 py-4">
                <dt className="label-mono text-muted-foreground">字符</dt>
                <dd className="mt-2 flex flex-wrap gap-1.5">
                  {GLYPH_OPTIONS.filter((g) => config[g.key]).map((g) => (
                    <span key={g.key} className="border border-border px-1.5 py-0.5 text-[12px]">
                      {g.label}
                    </span>
                  ))}
                  {glyphCount === 0 ? <span className="text-[13px] text-accent">尚未选择</span> : null}
                </dd>
              </div>
              <div className="px-5 py-4">
                <dt className="label-mono text-muted-foreground">
                  {config.gameMode === 'dictionary' ? '词库' : '时长'}
                </dt>
                <dd className="mt-1.5 text-[13px]">
                  {config.gameMode === 'dictionary'
                    ? selectedDictName
                    : config.gameMode === 'limit'
                      ? `${config.timeLimitSeconds || 60} 秒`
                      : '不限时，直到本局结算'}
                </dd>
              </div>
              <div className="px-5 py-4">
                <dt className="label-mono text-muted-foreground">难度</dt>
                <dd className="mt-1.5 text-[13px] text-muted-foreground">
                  由模型每轮给出，不在这里设定
                </dd>
              </div>
            </dl>

            <div className="border-t border-border p-5">
              <Button size="lg" className="w-full justify-between" onClick={handleStartGame}>
                <span>开始游戏</span>
                <span aria-hidden>→</span>
              </Button>
              <p className="mt-3 text-[12px] leading-5 text-muted-foreground">
                输入首字母即自动锁定目标，Tab 换目标，Shift 切中英文。
              </p>
            </div>
          </div>
        </aside>
      </div>
    </PageBody>
  );
}
