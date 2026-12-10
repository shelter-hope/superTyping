/**
 * 首页展示内容：机制、模式、怪物图鉴与按键说明。
 * 职责边界：纯静态文案数据；首页只负责布局与鉴权入口渲染。
 */
export const MECHANICS = [
  {
    index: '01',
    title: '自适应难度',
    body: '每次结算只走一小步：难度沿误差方向移动，单步封顶，永远留在 [0.15, 0.95] 之间。它不会突然把你甩下车，也不会让你停在舒适区。',
    data: 'D_t = clip(D_t−1 + k·(A − A*), ±δ)',
  },
  {
    index: '02',
    title: '遗传进化',
    body: '你的错字就是基因库。挑出得分最差的字符做父本，交叉、变异，生成下一轮真正能命中你弱点的字符组合。',
    data: 'parent = argmax(error × 2 + len × 0.5)',
  },
  {
    index: '03',
    title: '逐键档案',
    body: '每个字符的准确率、平均停顿、混淆方向都被单独记账。你看到的不是感觉，是具体到某个键的原始记录。',
    data: 'per-key accuracy · latency · confusion',
  },
];

export const MODES = [
  {
    index: 'A',
    title: '无尽适应',
    lead: '系统自动分析你的打字数据，生成针对性的字符组合。',
    items: ['自动识别易错字符', '动态调整难度', '无限轮次挑战'],
  },
  {
    index: 'B',
    title: '词源界定',
    lead: '上传自定义词库，在特定词汇范围内进行训练。',
    items: ['支持自定义词库', '专业术语训练', '编程语言练习'],
  },
];

export const MONSTERS = [
  { name: '普通型', note: '匀速前进，最容易处理的目标', points: '1 分', color: 'hsl(var(--monster-normal))' },
  { name: '攻击型', note: '定期生成新怪物，一错就连锁', points: '3 分', color: 'hsl(var(--monster-attacker))' },
  { name: '回避型', note: '30% 概率规避你的攻击', points: '2 分', color: 'hsl(var(--monster-evasive))' },
  { name: '智慧型', note: '吸引周围怪物，扎堆而来', points: '3 分', color: 'hsl(var(--monster-smart))' },
];

export const KEYS = [
  { keys: ['A–Z'], action: '敲击对应字符攻击怪物，首次输入自动锁定目标' },
  { keys: ['Tab'], action: '取消当前锁定，重新选择目标' },
  { keys: ['Shift'], action: '切换中英文输入模式' },
  { keys: ['Caps'], action: '切换大小写' },
];
