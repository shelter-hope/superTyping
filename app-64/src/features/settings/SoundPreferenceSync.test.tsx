// @vitest-environment jsdom
/**
 * SoundPreferenceSync 测试：未登录不请求、布尔值同步到本地配置、非布尔与失败静默、卸载后丢弃迟到结果。
 */
import { act, cleanup, render } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  user: { userId: 1 } as { userId: number } | null,
  updateConfig: vi.fn(),
  getUserConfig: vi.fn(),
}));

vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => ({ user: mocks.user }) }));
vi.mock('@/contexts/GameConfigContext', () => ({ useGameConfig: () => ({ updateConfig: mocks.updateConfig }) }));
vi.mock('@/services/user', () => ({ getUserConfig: mocks.getUserConfig }));

import { SoundPreferenceSync } from './SoundPreferenceSync';

beforeEach(() => {
  mocks.user = { userId: 1 };
  mocks.updateConfig.mockReset();
  mocks.getUserConfig.mockReset().mockResolvedValue({ isSoundEffect: false });
});

afterEach(cleanup);

describe('features/settings SoundPreferenceSync', () => {
  it('未登录时不请求用户配置', async () => {
    mocks.user = null;
    render(<SoundPreferenceSync />);

    await act(async () => {
      await Promise.resolve();
    });
    expect(mocks.getUserConfig).not.toHaveBeenCalled();
  });

  it('登录后把布尔型音效开关同步到本地配置', async () => {
    render(<SoundPreferenceSync />);

    await act(async () => {
      await Promise.resolve();
    });
    expect(mocks.getUserConfig).toHaveBeenCalledTimes(1);
    expect(mocks.updateConfig).toHaveBeenCalledWith({ soundEnabled: false });
  });

  it('非布尔值与请求失败都不覆盖本地配置', async () => {
    mocks.getUserConfig.mockResolvedValue({ isSoundEffect: 'yes' });
    const { unmount } = render(<SoundPreferenceSync />);
    await act(async () => {
      await Promise.resolve();
    });
    expect(mocks.updateConfig).not.toHaveBeenCalled();
    unmount();

    mocks.getUserConfig.mockRejectedValue(new Error('boom'));
    render(<SoundPreferenceSync />);
    await act(async () => {
      await Promise.resolve();
    });
    expect(mocks.updateConfig).not.toHaveBeenCalled();
  });

  it('卸载后丢弃迟到的配置响应', async () => {
    let resolve!: (value: { isSoundEffect: boolean }) => void;
    mocks.getUserConfig.mockReturnValue(new Promise((r) => (resolve = r)));
    const { unmount } = render(<SoundPreferenceSync />);

    unmount();
    resolve({ isSoundEffect: true });
    await act(async () => {
      await Promise.resolve();
    });

    expect(mocks.updateConfig).not.toHaveBeenCalled();
  });
});
