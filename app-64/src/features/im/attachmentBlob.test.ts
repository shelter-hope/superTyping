// @vitest-environment jsdom
/**
 * attachmentBlob 测试：附件对象 URL 的加载/卸载释放/失败回退，以及下载函数生成临时链接并回收。
 * 下载服务、URL API 与 a 标签点击均为替身，验证资源生命周期而不触达网络。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({ downloadAttachment: vi.fn() }));

vi.mock('@/services/im', () => ({ downloadAttachment: mocks.downloadAttachment }));

import { downloadAttachmentAsFile, useAttachmentObjectUrl } from './attachmentBlob';

let createObjectURL: ReturnType<typeof vi.fn>;
let revokeObjectURL: ReturnType<typeof vi.fn>;

beforeEach(() => {
  mocks.downloadAttachment.mockReset().mockResolvedValue(new Blob(['x'], { type: 'image/png' }));
  createObjectURL = vi.fn(() => 'blob:mock-url');
  revokeObjectURL = vi.fn();
  URL.createObjectURL = createObjectURL as typeof URL.createObjectURL;
  URL.revokeObjectURL = revokeObjectURL as typeof URL.revokeObjectURL;
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/im useAttachmentObjectUrl', () => {
  it('按附件 id 下载并生成对象 URL，卸载时释放', async () => {
    const { result, unmount } = renderHook(() => useAttachmentObjectUrl('31'));

    expect(result.current).toBe('');
    await waitFor(() => expect(result.current).toBe('blob:mock-url'));
    expect(mocks.downloadAttachment).toHaveBeenCalledWith(31);

    unmount();
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:mock-url');
  });

  it('下载失败时回退为空字符串且不生成 URL', async () => {
    mocks.downloadAttachment.mockRejectedValue(new Error('boom'));
    const { result } = renderHook(() => useAttachmentObjectUrl('32'));

    await act(async () => {
      await Promise.resolve();
    });
    expect(result.current).toBe('');
    expect(createObjectURL).not.toHaveBeenCalled();
  });

  it('附件 id 变化时重新加载', async () => {
    const { result, rerender } = renderHook(({ id }) => useAttachmentObjectUrl(id), {
      initialProps: { id: '1' },
    });
    await waitFor(() => expect(result.current).toBe('blob:mock-url'));

    rerender({ id: '2' });

    await waitFor(() => expect(mocks.downloadAttachment).toHaveBeenCalledWith(2));
  });
});

describe('features/im downloadAttachmentAsFile', () => {
  it('生成带文件名与对象 URL 的链接并点击下载，结束后回收 URL', async () => {
    const anchors: HTMLAnchorElement[] = [];
    const realCreateElement = document.createElement.bind(document);
    vi.spyOn(document, 'createElement').mockImplementation(((tag: string) => {
      const element = realCreateElement(tag);
      if (tag === 'a') anchors.push(element as HTMLAnchorElement);
      return element;
    }) as typeof document.createElement);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

    await downloadAttachmentAsFile('7', '报告.txt');

    expect(mocks.downloadAttachment).toHaveBeenCalledWith(7);
    expect(anchors[0].href).toBe('blob:mock-url');
    expect(anchors[0].download).toBe('报告.txt');
    expect(click).toHaveBeenCalledTimes(1);
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:mock-url');
  });

  it('文件名为空时回退 file', async () => {
    const anchors: HTMLAnchorElement[] = [];
    const realCreateElement = document.createElement.bind(document);
    vi.spyOn(document, 'createElement').mockImplementation(((tag: string) => {
      const element = realCreateElement(tag);
      if (tag === 'a') anchors.push(element as HTMLAnchorElement);
      return element;
    }) as typeof document.createElement);
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

    await downloadAttachmentAsFile('8', '');

    expect(anchors[0].download).toBe('file');
  });
});
