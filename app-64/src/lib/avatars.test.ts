import { describe, expect, it } from 'vitest';
import {
  PRESET_AVATARS,
  PRESET_SEEDS,
  buildAvatarDataUrl,
  getDefaultAvatar,
  getDisplayName,
  resolveAvatarUrl,
} from './avatars';

function decodeDataUrl(url: string): string {
  return decodeURIComponent(url.replace('data:image/svg+xml;charset=utf-8,', ''));
}

describe('lib/avatars 生成', () => {
  it('生成确定性的 SVG data URL', () => {
    const first = buildAvatarDataUrl('Felix');
    const second = buildAvatarDataUrl('Felix');

    expect(first).toBe(second);
    expect(first.startsWith('data:image/svg+xml;charset=utf-8,')).toBe(true);
    expect(decodeDataUrl(first)).toContain('<svg');
    expect(buildAvatarDataUrl('Luna')).not.toBe(first);
  });

  it('空白种子回退为 user', () => {
    expect(buildAvatarDataUrl('   ')).toBe(buildAvatarDataUrl('user'));
    expect(getDefaultAvatar('')).toBe(buildAvatarDataUrl('user'));
    expect(getDefaultAvatar('张三')).toBe(buildAvatarDataUrl('张三'));
  });

  it('预设头像保持短标识且与种子一一对应', () => {
    expect(PRESET_AVATARS).toHaveLength(PRESET_SEEDS.length);
    expect(PRESET_AVATARS[0]).toBe('preset:Felix');
  });
});

describe('lib/avatars 解析', () => {
  it('空值使用用户名生成默认头像', () => {
    expect(resolveAvatarUrl(null, '张三')).toBe(getDefaultAvatar('张三'));
    expect(resolveAvatarUrl('  ', '')).toBe(getDefaultAvatar('user'));
  });

  it('data URL 原样返回', () => {
    expect(resolveAvatarUrl('data:image/png;base64,abc', '张三')).toBe('data:image/png;base64,abc');
  });

  it('预设标识解析为对应 identicon，空种子回退用户名', () => {
    expect(resolveAvatarUrl('preset:Luna', '张三')).toBe(buildAvatarDataUrl('Luna'));
    expect(resolveAvatarUrl('preset:', '张三')).toBe(buildAvatarDataUrl('张三'));
  });

  it('历史 DiceBear 链接提取 seed 后就地生成', () => {
    expect(resolveAvatarUrl('https://api.dicebear.com/7.x/identicon/svg?seed=Luna', '张三')).toBe(
      buildAvatarDataUrl('Luna')
    );
    expect(resolveAvatarUrl('https://api.dicebear.com/7.x/identicon/svg', '张三')).toBe(
      buildAvatarDataUrl('张三')
    );
  });

  it('上传相对路径解析为后端资源地址', () => {
    const url = resolveAvatarUrl('uploads/avatar-1.png', '张三');

    expect(url).toContain('/uploads/avatar-1.png');
  });

  it('显示名优先昵称，空资料回退“用户”', () => {
    expect(getDisplayName(null)).toBe('用户');
    expect(getDisplayName({ username: 'alice', nickname: '爱丽丝' })).toBe('爱丽丝');
    expect(getDisplayName({ username: 'alice', nickname: '' })).toBe('alice');
  });
});
