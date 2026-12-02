/**
 * 头像生成与解析。
 *
 * 历史：后端曾有 GeometricIconGenerator（5×5 镜像 identicon，GitHub 初始头像同款算法），
 * 但从未被调用，已在清理零引用文件时删除；此后预设头像改为引用 api.dicebear.com，
 * 该域名在部分网络下不可达，头像会整片空白。这里把 identicon 算法移植到前端：
 * - 新用户没有头像时，按用户名生成独一无二的 identicon，不依赖外部服务；
 * - 预设头像同样由 seed 生成，离线可用；
 * - 历史数据里已存的 DiceBear 链接会解析出 seed 后就地重新生成，无需迁移数据库；
 * - 落库值用 `preset:<seed>` 短标识，长度远小于 avatar 列 255 的上限。
 */
import { resolveBackendAssetUrl } from '@/db/client';

/** 预设头像种子。顺序即界面展示顺序，改种子会改变对应头像图案。 */
export const PRESET_SEEDS = [
  'Felix',
  'Aneka',
  'Luna',
  'Max',
  'Bella',
  'Charlie',
  'Lucy',
  'Oliver',
  'Milo',
  'Daisy',
  'Leo',
  'Lily',
  'Robot1',
  'Robot2',
  'Robot3',
  'Robot4',
  'Pixel1',
  'Pixel2',
  'Pixel3',
  'Pixel4',
] as const;

/** 落库值：短标识，避免把长 data URL 写进 avatar 列。 */
export const PRESET_AVATARS = PRESET_SEEDS.map((seed) => `preset:${seed}`);

const PRESET_PREFIX = 'preset:';

const GRID_SIZE = 5;
const AVATAR_SIZE = 96;
const CELL_SIZE = AVATAR_SIZE / GRID_SIZE;

/** identicon 底色与块色：暖纸底 + 设计系统内的墨/朱/青/赭，保证与页面同源。 */
const IDENTICON_BG = '#ebe3d3';
const IDENTICON_COLORS = ['#b3402f', '#2f5e55', '#8c6a22', '#3d3730', '#6b4a3a'];

/** 32 位整数散列：同一 seed 永远得到同一张头像。 */
function hashSeed(seed: string): number {
  let hash = 0;
  for (let i = 0; i < seed.length; i += 1) {
    hash = (hash * 31 + seed.charCodeAt(i)) >>> 0;
  }
  return hash;
}

/**
 * 5×5 镜像方块（只算左 3 列，右侧镜像），与 GitHub 初始头像一致。
 * 若散列后填充块太少，补中间一列，避免出现几乎空白的头像。
 */
function identiconRects(hash: number): string {
  const filled: boolean[][] = Array.from({ length: GRID_SIZE }, () =>
    Array<boolean>(GRID_SIZE).fill(false)
  );
  let count = 0;
  for (let row = 0; row < GRID_SIZE; row += 1) {
    for (let col = 0; col < 3; col += 1) {
      const bit = (hash >>> (row * 3 + col)) & 1;
      if (!bit) continue;
      filled[row][col] = true;
      filled[row][GRID_SIZE - 1 - col] = true;
      count += col < 2 ? 2 : 1;
    }
  }
  if (count < 4) {
    for (let row = 0; row < GRID_SIZE; row += 1) {
      filled[row][2] = true;
    }
  }

  let rects = '';
  for (let row = 0; row < GRID_SIZE; row += 1) {
    for (let col = 0; col < GRID_SIZE; col += 1) {
      if (!filled[row][col]) continue;
      rects += `<rect x="${col * CELL_SIZE}" y="${row * CELL_SIZE}" width="${CELL_SIZE}" height="${CELL_SIZE}"/>`;
    }
  }
  return rects;
}

/** 生成可直接放进 <img src> 的 SVG data URL。 */
export function buildAvatarDataUrl(seed: string): string {
  const normalized = seed.trim() || 'user';
  const hash = hashSeed(normalized);
  const color = IDENTICON_COLORS[(hash >>> 21) % IDENTICON_COLORS.length];
  const svg =
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${AVATAR_SIZE} ${AVATAR_SIZE}" ` +
    `width="${AVATAR_SIZE}" height="${AVATAR_SIZE}">` +
    `<rect width="${AVATAR_SIZE}" height="${AVATAR_SIZE}" fill="${IDENTICON_BG}"/>` +
    `<g fill="${color}">${identiconRects(hash)}</g>` +
    '</svg>';
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
}

/** 兼容历史数据：从旧 DiceBear 链接中取回 seed。 */
const DICEBEAR_SEED = /[?&]seed=([^&]+)/;

/** 默认头像：按用户名生成独一无二的 identicon，未设置头像时使用。 */
export function getDefaultAvatar(username: string): string {
  return buildAvatarDataUrl(username || 'user');
}

/**
 * 把数据库里的 avatar 字段解析成可展示地址。
 * 依次处理：空值 → 本地预设 → 历史 DiceBear 链接 → 本地上传的相对路径。
 */
export function resolveAvatarUrl(raw: string | null | undefined, username: string): string {
  const value = (raw ?? '').trim();
  const fallbackSeed = (username || '').trim() || 'user';
  if (!value) return getDefaultAvatar(fallbackSeed);
  if (value.startsWith('data:')) return value;
  if (value.startsWith(PRESET_PREFIX)) {
    return buildAvatarDataUrl(value.slice(PRESET_PREFIX.length) || fallbackSeed);
  }
  if (value.includes('api.dicebear.com')) {
    const match = DICEBEAR_SEED.exec(value);
    return buildAvatarDataUrl(match ? decodeURIComponent(match[1]) : fallbackSeed);
  }
  return resolveBackendAssetUrl(value) || getDefaultAvatar(fallbackSeed);
}

/** 获取显示名称（优先使用昵称，否则使用用户名）。 */
export function getDisplayName(profile: { username: string; nickname?: string | null } | null): string {
  if (!profile) return '用户';
  return profile.nickname || profile.username;
}
