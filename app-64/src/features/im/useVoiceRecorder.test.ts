// @vitest-environment jsdom
/**
 * useVoiceRecorder 单测：麦克风授权失败、录制计时、完成回调、取消丢弃与 60 秒自动停止。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useVoiceRecorder } from './useVoiceRecorder';

class FakeMediaRecorder {
  static last: FakeMediaRecorder | null = null;
  state: 'inactive' | 'recording' = 'inactive';
  mimeType = 'audio/webm';
  ondataavailable: ((event: { data: Blob }) => void) | null = null;
  onstop: (() => void) | null = null;
  constructor(_stream: unknown) {
    FakeMediaRecorder.last = this;
  }
  start() {
    this.state = 'recording';
  }
  stop() {
    this.state = 'inactive';
    this.onstop?.();
  }
}

const trackStop = vi.fn();

beforeEach(() => {
  FakeMediaRecorder.last = null;
  trackStop.mockReset();
  vi.stubGlobal('MediaRecorder', FakeMediaRecorder);
  Object.defineProperty(navigator, 'mediaDevices', {
    configurable: true,
    value: { getUserMedia: vi.fn(async () => ({ getTracks: () => [{ stop: trackStop }] })) },
  });
  vi.useFakeTimers();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('features/im useVoiceRecorder', () => {
  it('麦克风授权失败给出提示且不进入录制', async () => {
    (navigator.mediaDevices.getUserMedia as ReturnType<typeof vi.fn>).mockRejectedValueOnce(new Error('denied'));
    const { result } = renderHook(() => useVoiceRecorder(vi.fn()));

    await act(async () => {
      await result.current.start();
    });
    expect(result.current.error).toBe('无法访问麦克风，请检查浏览器权限');
    expect(result.current.recording).toBe(false);
  });

  it('录制计时并在停止时回调音频文件', async () => {
    const onComplete = vi.fn();
    const { result } = renderHook(() => useVoiceRecorder(onComplete));

    await act(async () => {
      await result.current.start();
    });
    expect(result.current.recording).toBe(true);
    expect(FakeMediaRecorder.last?.state).toBe('recording');

    act(() => vi.advanceTimersByTime(2000));
    expect(result.current.seconds).toBe(2);

    const recorder = FakeMediaRecorder.last!;
    act(() => {
      recorder.ondataavailable?.({ data: new Blob(['voice'], { type: 'audio/webm' }) });
      result.current.stop();
    });

    expect(onComplete).toHaveBeenCalledTimes(1);
    const file = onComplete.mock.calls[0][0] as File;
    expect(file.name).toMatch(/^voice-\d+\.webm$/);
    expect(result.current.recording).toBe(false);
    expect(result.current.seconds).toBe(0);
    expect(trackStop).toHaveBeenCalled();
  });

  it('取消录制丢弃数据且不回调', async () => {
    const onComplete = vi.fn();
    const { result } = renderHook(() => useVoiceRecorder(onComplete));

    await act(async () => {
      await result.current.start();
    });
    const recorder = FakeMediaRecorder.last!;
    act(() => {
      recorder.ondataavailable?.({ data: new Blob(['voice'], { type: 'audio/webm' }) });
      result.current.cancel();
    });
    expect(onComplete).not.toHaveBeenCalled();
    expect(result.current.recording).toBe(false);
  });

  it('达到 60 秒上限自动停止', async () => {
    const onComplete = vi.fn();
    const { result } = renderHook(() => useVoiceRecorder(onComplete));

    await act(async () => {
      await result.current.start();
    });
    act(() => vi.advanceTimersByTime(60_000));
    expect(FakeMediaRecorder.last?.state).toBe('inactive');
    expect(result.current.recording).toBe(false);
  });

  it('重复 start 不会创建第二个录制器', async () => {
    const { result } = renderHook(() => useVoiceRecorder(vi.fn()));

    await act(async () => {
      await result.current.start();
    });
    const first = FakeMediaRecorder.last;
    await act(async () => {
      await result.current.start();
    });
    expect(FakeMediaRecorder.last).toBe(first);
  });
});
