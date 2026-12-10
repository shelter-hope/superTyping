/** 准备页模式目录：value 与后端 gameMode 对齐，文案集中维护避免页面硬编码。 */
export const PREPARE_MODES = [
  {
    value: 'endless' as const,
    title: '无尽适应',
    en: 'ENDLESS',
    desc: '打完一局，字库就按这一局的失误重排一次。难度跟着你走，不跟着设定走。',
  },
  {
    value: 'limit' as const,
    title: '限时冲刺',
    en: 'TIMED',
    desc: '固定时间里尽可能多打。适合热身，也适合验证某个键位到底练没练成。',
  },
  {
    value: 'dictionary' as const,
    title: '词源界定',
    en: 'LEXICAL',
    desc: '只从指定词库出词。专业术语、代码关键字、自己的高频词都可以。',
  },
];

export type PrepareModeValue = (typeof PREPARE_MODES)[number]['value'];
