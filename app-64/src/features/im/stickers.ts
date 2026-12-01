export const STICKERS = [
  { id: 'smile', char: '😄', label: '微笑' },
  { id: 'wave', char: '👋', label: '挥手' },
  { id: 'gg', char: '🏀', label: '好球' },
  { id: 'fire', char: '🔥', label: '加油' },
  { id: 'think', char: '🤔', label: '思考' },
] as const;

export type StickerId = (typeof STICKERS)[number]['id'];

export function stickerSrc(id: string): string {
  return `/stickers/${id}.svg`;
}

export function isSticker(id: string): boolean {
  return STICKERS.some((sticker) => sticker.id === id);
}
