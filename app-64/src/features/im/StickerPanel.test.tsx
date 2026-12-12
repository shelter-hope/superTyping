// @vitest-environment jsdom
/**
 * StickerPanel 组件测试：内置表情发送、我的表情包加载/空态/上传/移除、关闭回调。
 * IM 服务与附件对象 URL 全部 mock，验证面板状态流转而不触达网络。
 */
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { StickerDTO } from '@/types/database';

const mocks = vi.hoisted(() => ({
  getStickers: vi.fn(),
  addSticker: vi.fn(),
  removeSticker: vi.fn(),
  uploadAttachment: vi.fn(),
}));

vi.mock('@/services/im', () => ({
  getStickers: mocks.getStickers,
  addSticker: mocks.addSticker,
  removeSticker: mocks.removeSticker,
  uploadAttachment: mocks.uploadAttachment,
}));
vi.mock('./attachmentBlob', () => ({ useAttachmentObjectUrl: () => 'blob:sticker' }));
vi.mock('./stickers', () => ({ STICKERS: [{ id: 'builtin-1', char: '😀' }] }));

import { StickerPanel } from './StickerPanel';

const sticker = { id: 11, attachmentId: 99 } as StickerDTO;

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset());
  mocks.getStickers.mockResolvedValue([sticker]);
  mocks.addSticker.mockResolvedValue(undefined);
  mocks.removeSticker.mockResolvedValue(undefined);
  mocks.uploadAttachment.mockResolvedValue({ id: 7 });
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/im StickerPanel', () => {
  it('默认展示内置表情，选择后发送并关闭', () => {
    const onPick = vi.fn();
    const onClose = vi.fn();
    render(<StickerPanel onPick={onPick} onClose={onClose} />);

    fireEvent.click(screen.getByRole('button', { name: '😀' }));

    expect(onPick).toHaveBeenCalledWith('😀', 'emoji');
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('关闭按钮触发 onClose', () => {
    const onClose = vi.fn();
    render(<StickerPanel onPick={vi.fn()} onClose={onClose} />);

    fireEvent.click(screen.getByRole('button', { name: '关闭' }));
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('我的表情包为空时展示空态', async () => {
    mocks.getStickers.mockResolvedValue([]);
    render(<StickerPanel onPick={vi.fn()} onClose={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: '我的表情包' }));

    await waitFor(() => expect(screen.getByText(/还没有收藏表情包/)).toBeTruthy());
    expect(mocks.getStickers).toHaveBeenCalledTimes(1);
  });

  it('加载失败时记录错误并结束加载态', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    mocks.getStickers.mockRejectedValue(new Error('boom'));
    render(<StickerPanel onPick={vi.fn()} onClose={vi.fn()} />);

    fireEvent.click(screen.getByRole('button', { name: '我的表情包' }));

    await waitFor(() => expect(errorSpy).toHaveBeenCalled());
    expect(screen.getByText(/还没有收藏表情包/)).toBeTruthy();
  });

  it('已有表情包时点击缩略图发送附件 id', async () => {
    const onPick = vi.fn();
    const onClose = vi.fn();
    render(<StickerPanel onPick={onPick} onClose={onClose} />);

    fireEvent.click(screen.getByRole('button', { name: '我的表情包' }));
    await waitFor(() => expect(screen.getByTitle('发送')).toBeTruthy());

    fireEvent.click(screen.getByTitle('发送'));
    expect(onPick).toHaveBeenCalledWith('99', 'sticker');
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('上传表情后重新加载我的表情包', async () => {
    const { container } = render(<StickerPanel onPick={vi.fn()} onClose={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: '我的表情包' }));
    await waitFor(() => expect(mocks.getStickers).toHaveBeenCalledTimes(1));

    const file = new File(['x'], 's.png', { type: 'image/png' });
    const input = container.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, { target: { files: [file] } });

    await waitFor(() => expect(mocks.uploadAttachment).toHaveBeenCalledWith(file, 8));
    expect(mocks.addSticker).toHaveBeenCalledWith(7);
    await waitFor(() => expect(mocks.getStickers).toHaveBeenCalledTimes(2));
  });

  it('移除表情后从列表剔除', async () => {
    render(<StickerPanel onPick={vi.fn()} onClose={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: '我的表情包' }));
    await waitFor(() => expect(screen.getByTitle('从我的表情包移除')).toBeTruthy());

    fireEvent.click(screen.getByTitle('从我的表情包移除'));

    await waitFor(() => expect(mocks.removeSticker).toHaveBeenCalledWith(11));
    await waitFor(() => expect(screen.queryByTitle('从我的表情包移除')).toBeNull());
  });
});
