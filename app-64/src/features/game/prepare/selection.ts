/**
 * 准备页的推荐应用与开局校验：把接口响应/表单选择解析成配置补丁或用户可读错误。
 * 职责边界：纯函数、不触网不弹窗；toast 与导航由页面执行，便于单测覆盖边界条件。
 */
import type { GameConfig } from '@/types/game';
import type { CustomDictionary } from '@/types/database';
import type { GameRecommendResponse } from '@/services/game';
import { selectedCharsLabel } from '@/features/game/utils/gameRuntime';

export interface RecommendApplication {
  patch: Partial<GameConfig>;
  /** 推荐词库被选中时固定为 'recommend'；无推荐词时保持页面原选择不变 */
  selectedDictId?: string;
  selectedSystemDictId?: string;
  description: string;
}

export function buildRecommendApplication(
  config: GameConfig,
  response: GameRecommendResponse,
): RecommendApplication {
  const mode = (response.suggestedMode as GameConfig['gameMode']) || 'endless';
  const words = response.previewWords ?? [];
  if (words.length > 0) {
    return {
      patch: {
        gameMode: 'dictionary',
        customDictionary: words,
        customDictIds: [],
        systemDictIds: [],
        selectedChars: selectedCharsLabel(config),
      },
      selectedDictId: 'recommend',
      selectedSystemDictId: '',
      description:
        response.summary ?? `已为你生成 ${words.length} 个推荐练习词，点击「开始游戏」即可使用。`,
    };
  }
  return {
    patch: { gameMode: mode },
    description: response.summary ?? '建议使用无尽适应模式，多玩几局后会给出更针对性的推荐。',
  };
}

export interface StartConfigResolution {
  /** 校验失败时的提示；存在时不得开局 */
  error?: { title: string; description: string };
  patch?: Partial<GameConfig>;
}

export function resolveStartConfig(
  config: GameConfig,
  dictionaries: CustomDictionary[],
  selectedDictId: string,
  selectedSystemDictId: string,
): StartConfigResolution {
  if (config.gameMode !== 'dictionary') {
    return { patch: { selectedChars: selectedCharsLabel(config) } };
  }

  const usingRecommend =
    selectedDictId === 'recommend' && (config.customDictionary?.length ?? 0) > 0;
  const selectedDict =
    selectedDictId && selectedDictId !== 'recommend'
      ? dictionaries.find((dict) => String(dict.dictId) === selectedDictId)
      : undefined;
  if (selectedDictId && selectedDictId !== 'recommend' && !selectedDict) {
    return { error: { title: '词库不存在', description: '请重新选择词库' } };
  }
  if (selectedDict && selectedDict.wordCount === 0 && !selectedDict.words?.length) {
    return { error: { title: '词库是空的', description: '这个词库还没有可用词语' } };
  }
  const systemId = selectedSystemDictId ? Number(selectedSystemDictId) : undefined;
  if (!usingRecommend && !selectedDict && !systemId) {
    return {
      error: {
        title: '请选择词库',
        description: '词源界定模式需要选择自定义词库、系统词库，或使用推荐词',
      },
    };
  }

  return {
    patch: {
      customDictionary: usingRecommend
        ? config.customDictionary
        : selectedDict?.words?.length
          ? selectedDict.words
          : undefined,
      customDictIds: selectedDict ? [selectedDict.dictId] : [],
      systemDictIds: systemId ? [systemId] : [],
      selectedChars: selectedCharsLabel(config),
    },
  };
}
