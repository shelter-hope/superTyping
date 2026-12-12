// @vitest-environment jsdom
/**
 * ChatComposer 组件测试：输入联动、Enter/Shift+Enter、禁言只读、发送中态、
 * 贴纸面板开合、附件选择、群聊 @候选与引用取消、录音条交互。
 * 录音器与表情面板均 mock，聚焦写信栏自身的编排逻辑。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { MessageDTO } from '@/types/database';

const recorder = vi.hoisted(() => ({
  recording: false,
  seconds: 0,
  error: '',
  start: vi.fn(),
  stop: vi.fn(),
  cancel: vi.fn(),
}));

vi.mock('./useVoiceRecorder', () => ({ useVoiceRecorder: () => recorder }));
vi.mock('./StickerPanel', () => ({
  StickerPanel: ({ onPick, onClose }: { onPick: (content: string, type: string) => void; onClose: () => void }) => (
    <div data-testid="sticker-panel">
      <button type="button" onClick={() => onPick('😀', 'emoji')}>
        选择贴纸
      </button>
      <button type="button" onClick={onClose}>
        关闭贴纸面板
      </button>
    </div>
  ),
}));

import { ChatComposer } from './ChatComposer';

const members = [
  { userId: 1, username: '我', role: 1, muted: false },
  { userId: 2, username: '张三', nickname: '小张', role: 2, muted: true },
];

function makeProps(overrides: Partial<Parameters<typeof ChatComposer>[0]> = {}) {
  return {
    input: '',
    setInput: vi.fn(),
    sending: false,
    iAmMuted: false,
    isGroup: false,
    members,
    userId: 1,
    quoteTarget: null,
    setQuoteTarget: vi.fn(),
    onSend: vi.fn(),
    onSticker: vi.fn(),
    onVoice: vi.fn(),
    onFile: vi.fn(),
    notifyTyping: vi.fn(),
    ...overrides,
  };
}

beforeEach(() => {
  recorder.recording = false;
  recorder.seconds = 0;
  recorder.error = '';
  Object.values(recorder).forEach((value) => {
    if (typeof value === 'function' && 'mockReset' in value) value.mockReset();
  });
});

afterEach(() => cleanup());

describe('features/im ChatComposer', () => {
  it('输入时同步回传内容并通知 typing', () => {
    const props = makeProps();
    render(<ChatComposer {...props} />);

    fireEvent.change(screen.getByPlaceholderText(/输入消息/), { target: { value: '你好' } });

    expect(props.setInput).toHaveBeenCalledWith('你好');
    expect(props.notifyTyping).toHaveBeenCalledWith('你好');
  });

  it('Enter 发送，Shift+Enter 不发送', () => {
    const props = makeProps({ input: '待发送' });
    render(<ChatComposer {...props} />);
    const textarea = screen.getByPlaceholderText(/输入消息/);

    fireEvent.keyDown(textarea, { key: 'Enter', shiftKey: true });
    expect(props.onSend).not.toHaveBeenCalled();

    fireEvent.keyDown(textarea, { key: 'Enter' });
    expect(props.onSend).toHaveBeenCalledTimes(1);
  });

  it('空输入或禁言时发送按钮不可用', () => {
    const { rerender } = render(<ChatComposer {...makeProps()} />);
    expect((screen.getByRole('button', { name: /发送/ }) as HTMLButtonElement).disabled).toBe(true);

    rerender(<ChatComposer {...makeProps({ input: '内容', iAmMuted: true })} />);
    expect((screen.getByRole('button', { name: /发送/ }) as HTMLButtonElement).disabled).toBe(true);
    expect((screen.getByPlaceholderText('已被群主禁言，暂时无法发言') as HTMLTextAreaElement).disabled).toBe(true);
  });

  it('发送中禁用输入并显示加载态', () => {
    const { container } = render(<ChatComposer {...makeProps({ input: '内容', sending: true })} />);

    expect((screen.getByPlaceholderText(/输入消息/) as HTMLTextAreaElement).disabled).toBe(true);
    expect((screen.getByRole('button', { name: '贴纸' }) as HTMLButtonElement).disabled).toBe(true);
    // 加载时按钮文案被 spinner 顶替，按结构定位发送按钮
    const sendButton = container.querySelector('button.h-10.w-24') as HTMLButtonElement;
    expect(sendButton.disabled).toBe(true);
    expect(sendButton.querySelector('.animate-spin')).toBeTruthy();
    expect(screen.queryByText('发送')).toBeNull();
  });

  it('贴纸面板开合与选择回调', () => {
    const props = makeProps();
    render(<ChatComposer {...props} />);

    fireEvent.click(screen.getByRole('button', { name: '贴纸' }));
    expect(screen.getByTestId('sticker-panel')).toBeTruthy();

    fireEvent.click(screen.getByText('选择贴纸'));
    expect(props.onSticker).toHaveBeenCalledWith('😀', 'emoji');
    expect(screen.queryByTestId('sticker-panel')).toBeNull();
  });

  it('附件按钮选择文件后回调 onFile', () => {
    const props = makeProps();
    const { container } = render(<ChatComposer {...props} />);
    const input = container.querySelector('input[type="file"]') as HTMLInputElement;
    const file = new File(['x'], 'a.txt', { type: 'text/plain' });

    fireEvent.change(input, { target: { files: [file] } });

    expect(props.onFile).toHaveBeenCalledWith(file);
    expect(input.value).toBe('');
  });

  it('群聊 @ 候选按输入过滤，选择后补全昵称', () => {
    const props = makeProps({ isGroup: true, input: '嗨 @小' });
    render(<ChatComposer {...props} />);

    expect(screen.getByText('小张')).toBeTruthy();
    expect(screen.queryByText('全体成员')).toBeTruthy();

    fireEvent.click(screen.getByText('小张'));
    expect(props.setInput).toHaveBeenCalledWith('嗨 @小张 ');
  });

  it('非群聊不展示 @ 候选', () => {
    render(<ChatComposer {...makeProps({ isGroup: false, input: '@小' })} />);

    expect(screen.queryByText('小张')).toBeNull();
  });

  it('引用目标展示预览并可取消', () => {
    const quote = { id: 9, senderName: '张三', content: '原消息', type: 'text', sendTime: '' } as MessageDTO;
    const props = makeProps({ quoteTarget: quote });
    render(<ChatComposer {...props} />);

    expect(screen.getByText('引用回复')).toBeTruthy();
    expect(screen.getByText(/张三：原消息/)).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: '取消引用' }));
    expect(props.setQuoteTarget).toHaveBeenCalledWith(null);
  });

  it('录音中展示录音条，取消与停止分别回调', () => {
    recorder.recording = true;
    recorder.seconds = 12;
    render(<ChatComposer {...makeProps()} />);

    expect(screen.getByText(/录音中/)).toBeTruthy();
    expect(screen.getByText('12s')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /取消/ }));
    expect(recorder.cancel).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /停止并发送/ }));
    expect(recorder.stop).toHaveBeenCalledTimes(1);
  });

  it('录音失败时展示错误文案', () => {
    recorder.error = '无法访问麦克风，请检查浏览器权限';
    render(<ChatComposer {...makeProps()} />);

    expect(screen.getByText('无法访问麦克风，请检查浏览器权限')).toBeTruthy();
  });
});
