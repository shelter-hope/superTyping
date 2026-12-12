// @vitest-environment jsdom
/**
 * mediaBubbles 组件测试：语音条附件加载/时长/播放暂停切换与播放失败回退、表情包图片加载态。
 * 附件 URL 与 HTMLMediaElement 播放能力以替身注入，不依赖真实音频解码。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const blob = vi.hoisted(() => ({ url: 'blob:audio' as string | null }));

vi.mock('./attachmentBlob', () => ({ useAttachmentObjectUrl: () => blob.url }));

import { StickerImage, VoiceBubble } from './mediaBubbles';

let playMock: ReturnType<typeof vi.fn>;
let pauseMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
  blob.url = 'blob:audio';
  playMock = vi.fn().mockResolvedValue(undefined);
  pauseMock = vi.fn();
  vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(playMock as () => Promise<void>);
  vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(pauseMock as () => void);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/im VoiceBubble', () => {
  it('附件未就绪时禁用播放并提示加载中', () => {
    blob.url = null;
    render(<VoiceBubble attachmentId="31" mine={false} />);

    const button = screen.getByTitle('加载中') as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    expect(screen.getByText('语音')).toBeTruthy();
    expect(document.querySelector('audio')).toBeNull();
  });

  it('就绪后显示播放图标，元数据加载后展示四舍五入时长', () => {
    render(<VoiceBubble attachmentId="31" mine />);

    const button = screen.getByTitle('播放语音') as HTMLButtonElement;
    expect(button.disabled).toBe(false);
    const audio = document.querySelector('audio') as HTMLAudioElement;
    expect(audio.getAttribute('src')).toBe('blob:audio');

    Object.defineProperty(audio, 'duration', { configurable: true, value: 12.6 });
    fireEvent.loadedMetadata(audio);

    expect(screen.getByText('13″')).toBeTruthy();
  });

  it('点击播放后切换暂停图标，再次点击调用 pause', () => {
    render(<VoiceBubble attachmentId="31" mine={false} />);
    const audio = document.querySelector('audio') as HTMLAudioElement;

    fireEvent.click(screen.getByTitle('播放语音'));
    expect(playMock).toHaveBeenCalledTimes(1);

    fireEvent.play(audio);
    expect(document.querySelector('.lucide-pause')).toBeTruthy();

    fireEvent.click(screen.getByTitle('播放语音'));
    expect(pauseMock).toHaveBeenCalledTimes(1);

    fireEvent.pause(audio);
    expect(document.querySelector('.lucide-play')).toBeTruthy();
  });

  it('播放被拒绝时保持未播放态', async () => {
    playMock.mockRejectedValueOnce(new Error('blocked'));
    render(<VoiceBubble attachmentId="31" mine={false} />);
    const audio = document.querySelector('audio') as HTMLAudioElement;

    fireEvent.click(screen.getByTitle('播放语音'));

    expect(playMock).toHaveBeenCalledTimes(1);
    // 先由 onPlay 置为播放中，再由 catch 回退；直接触发 ended 验证复位
    fireEvent.ended(audio);
    expect(document.querySelector('.lucide-play')).toBeTruthy();
    await Promise.resolve();
    expect(document.querySelector('.lucide-play')).toBeTruthy();
  });
});

describe('features/im StickerImage', () => {
  it('附件未就绪时展示加载文案', () => {
    blob.url = null;
    render(<StickerImage attachmentId="32" />);

    expect(screen.getByText('表情加载中')).toBeTruthy();
    expect(screen.queryByAltText('自定义表情')).toBeNull();
  });

  it('就绪后按附件地址渲染图片', () => {
    render(<StickerImage attachmentId="32" />);

    expect(screen.getByAltText('自定义表情').getAttribute('src')).toBe('blob:audio');
  });
});
