/**
 * 准备页字符类型偏好：按模式拉取服务端配置、刷开关并持久化。
 * 职责边界：只处理字符类型接口与失败提示；模式切换时机由页面决定。
 */
import { useCallback, useEffect, useRef } from 'react';
import { getGameCharTypes, updateGameCharTypes } from '@/services/game';
import type { GameConfig } from '@/types/game';
import { selectedCharsLabel } from '@/features/game/utils/gameRuntime';
import { charTypesFromConfig, glyphFlagsFromCharTypes } from './glyphs';

type ToastFn = (options: { title: string; description?: string; variant?: 'destructive' }) => void;

export function useCharTypePreference(
  userId: number | undefined,
  config: GameConfig,
  updateConfig: (patch: Partial<GameConfig>) => void,
  toast: ToastFn,
) {
  // 依赖用 ref 持有最新值：effect 只应在 userId 变化时触发一次，避免 gameMode 变化叠加重请求
  const configRef = useRef(config);
  configRef.current = config;
  const updateConfigRef = useRef(updateConfig);
  updateConfigRef.current = updateConfig;

  const loadCharTypesForMode = useCallback(
    async (mode: GameConfig['gameMode']) => {
      if (!userId) return;
      try {
        const dto = await getGameCharTypes(mode);
        const flags = glyphFlagsFromCharTypes(dto);
        const next = { ...configRef.current, ...flags };
        updateConfigRef.current({
          ...flags,
          selectedChars: selectedCharsLabel(next),
        });
      } catch (e) {
        console.error('加载字符类型配置失败:', e);
      }
    },
    [userId],
  );

  // 首次进入为当前模式加载一次；刻意不监听 gameMode，模式切换由页面显式调用
  useEffect(() => {
    if (!userId) return;
    void loadCharTypesForMode(configRef.current.gameMode);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userId]);

  const persistCharTypes = useCallback(
    async (next: GameConfig) => {
      const charTypes = charTypesFromConfig(next);
      if (charTypes.length === 0) {
        toast({
          title: '至少选择一种字符类型',
          description: '请至少保留一种字符类型，否则无法生成练习内容。',
          variant: 'destructive',
        });
        return false;
      }
      try {
        await updateGameCharTypes(next.gameMode, charTypes);
        return true;
      } catch (e) {
        console.error('保存字符类型配置失败:', e);
        toast({
          title: '保存失败',
          description: e instanceof Error ? e.message : '请稍后重试',
          variant: 'destructive',
        });
        return false;
      }
    },
    [toast],
  );

  return { loadCharTypesForMode, persistCharTypes };
}
