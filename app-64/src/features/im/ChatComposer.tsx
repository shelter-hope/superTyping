/**
 * IM 写信栏：文本发送、贴纸、语音、附件、@提及与引用回复。
 * 职责边界：只维护输入框相关 UI 状态与录音器；输入内容与发送编排由 useChatSession 持有。
 */
import { useEffect, useRef, useState } from 'react';
import { Loader2, Mic, Paperclip, Send, Smile, Square, X } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import type { GroupMemberDTO, MessageDTO } from '@/types/database';
import { previewText } from './messageMerge';
import { ALL_LABEL, filterMentionCandidates } from './mentions';
import { StickerPanel } from './StickerPanel';
import { useVoiceRecorder } from './useVoiceRecorder';

interface ChatComposerProps {
  input: string;
  setInput: (value: string) => void;
  sending: boolean;
  /** 群主禁言中的成员本地只读；服务端发送校验仍有兜底 */
  iAmMuted: boolean;
  isGroup: boolean;
  members: GroupMemberDTO[];
  userId?: number;
  quoteTarget: MessageDTO | null;
  setQuoteTarget: (message: MessageDTO | null) => void;
  onSend: () => void;
  onSticker: (content: string, type?: string) => void;
  onVoice: (file: File) => void;
  onFile: (file: File) => void;
  notifyTyping: (value: string) => void;
}

export function ChatComposer({
  input,
  setInput,
  sending,
  iAmMuted,
  isGroup,
  members,
  userId,
  quoteTarget,
  setQuoteTarget,
  onSend,
  onSticker,
  onVoice,
  onFile,
  notifyTyping,
}: ChatComposerProps) {
  const [stickerOpen, setStickerOpen] = useState(false);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const recorder = useVoiceRecorder(onVoice);

  // 发送完成后回到输入框（sending 翻转时机即发送结束）
  useEffect(() => {
    if (textareaRef.current && !sending) {
      textareaRef.current.focus();
    }
  }, [sending]);

  // 群聊 @ 候选：输入末尾出现 @query（不含空白且 ≤20 字）时弹出
  const atIndex = isGroup ? input.lastIndexOf('@') : -1;
  const mentionQuery = atIndex >= 0 ? input.slice(atIndex + 1) : '';
  const mentionActive = isGroup && atIndex >= 0 && mentionQuery.length <= 20 && !/\s/.test(mentionQuery);
  const mentionCandidates = mentionActive ? filterMentionCandidates(mentionQuery, members, userId) : [];

  function pickMention(name: string) {
    if (atIndex < 0) return;
    setInput(input.slice(0, atIndex) + '@' + name + ' ');
    textareaRef.current?.focus();
  }

  function handleKeyDown(e: React.KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      onSend();
    }
  }

  return (
    <div className="relative border-t border-border bg-card p-3 sm:p-4">
      <div className="mb-2 flex items-center justify-between gap-3">
        <span className="label-mono text-[12px]">输入 · MESSAGE</span>
        <div className="flex items-center gap-1">
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="h-8 w-8"
            aria-label="贴纸"
            title="贴纸"
            onClick={() => setStickerOpen((open) => !open)}
            disabled={sending || iAmMuted}
          >
            <Smile className="h-4 w-4" />
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="h-8 w-8"
            aria-label={recorder.recording ? '停止录音' : '语音消息'}
            title={recorder.recording ? '停止录音' : '语音消息（最长 60 秒）'}
            onClick={() => (recorder.recording ? recorder.stop() : recorder.start())}
            disabled={sending || iAmMuted}
          >
            <Mic className="h-4 w-4" />
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="h-8 w-8"
            aria-label="附件"
            title="附件"
            onClick={() => fileRef.current?.click()}
            disabled={sending || iAmMuted}
          >
            <Paperclip className="h-4 w-4" />
          </Button>
          <input
            ref={fileRef}
            type="file"
            accept="image/jpeg,image/png,image/gif,image/webp,.pdf,.txt,.zip"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              e.target.value = '';
              if (file) onFile(file);
            }}
          />
        </div>
      </div>

      {stickerOpen && (
        <div className="relative mb-3">
          <StickerPanel
            onPick={(content, type) => {
              setStickerOpen(false);
              onSticker(content, type);
            }}
            onClose={() => setStickerOpen(false)}
          />
        </div>
      )}

      {recorder.recording && (
        <div className="mb-3 flex items-center justify-between border border-border bg-muted/40 px-4 py-2">
          <span className="flex items-center gap-2 text-[13px]">
            <span aria-hidden className="h-2 w-2 animate-pulse rounded-full bg-destructive" />
            录音中 · <span className="mono-num">{recorder.seconds}s</span>
            <span className="text-[12px] text-muted-foreground">最长 60 秒</span>
          </span>
          <span className="flex items-center gap-2">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 rounded-none px-2 text-[12px]"
              onClick={recorder.cancel}
            >
              <X className="mr-1 h-3 w-3" />
              取消
            </Button>
            <Button
              type="button"
              size="sm"
              className="h-7 rounded-none px-3 text-[12px]"
              onClick={recorder.stop}
            >
              <Square className="mr-1 h-3 w-3" />
              停止并发送
            </Button>
          </span>
        </div>
      )}
      {recorder.error && !recorder.recording && (
        <p className="mb-2 text-[12px] text-destructive">{recorder.error}</p>
      )}

      {mentionActive && (
        <div className="mb-2 border border-border bg-background shadow-lg">
          <ul className="max-h-[180px] overflow-y-auto">
            {mentionCandidates.map((m) => (
              <li key={m.userId}>
                <button
                  type="button"
                  className="flex w-full items-center gap-2 px-3 py-2 text-left text-[13px] hover:bg-muted/40"
                  onClick={() => pickMention(m.nickname || m.username || '')}
                >
                  <span className="truncate">{m.nickname || m.username}</span>
                  {m.muted && <span className="text-[12px] text-muted-foreground">已禁言</span>}
                </button>
              </li>
            ))}
            <li>
              <button
                type="button"
                className="flex w-full items-center gap-2 px-3 py-2 text-left text-[13px] hover:bg-muted/40"
                onClick={() => pickMention(ALL_LABEL)}
              >
                <span className="truncate font-medium">{ALL_LABEL}</span>
                <span className="text-[12px] text-muted-foreground">通知所有人</span>
              </button>
            </li>
          </ul>
        </div>
      )}

      {quoteTarget && (
        <div className="mb-2 flex items-center justify-between gap-2 border-l-2 border-foreground bg-muted/40 px-3 py-2">
          <div className="min-w-0">
            <p className="label-mono text-[12px] text-muted-foreground">引用回复</p>
            <p className="truncate text-[12.5px]">
              {quoteTarget.senderName || '消息'}：{previewText(quoteTarget)}
            </p>
          </div>
          <button
            type="button"
            aria-label="取消引用"
            className="shrink-0 text-muted-foreground hover:text-foreground"
            onClick={() => setQuoteTarget(null)}
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      <div className="flex items-end gap-3">
        <Textarea
          ref={textareaRef}
          value={input}
          onChange={(e) => {
            setInput(e.target.value);
            notifyTyping(e.target.value);
          }}
          onKeyDown={handleKeyDown}
          placeholder={
            iAmMuted ? '已被群主禁言，暂时无法发言' : '输入消息... (Shift+Enter换行，Enter发送)'
          }
          className="max-h-[140px] min-h-[64px] flex-1 resize-none rounded-none border-border bg-background text-[13px] shadow-none"
          disabled={sending || iAmMuted}
        />
        <Button
          onClick={onSend}
          disabled={!input.trim() || sending || iAmMuted}
          className="h-10 w-24 shrink-0"
        >
          {sending ? (
            <Loader2 className="h-4 w-4 animate-spin" />
          ) : (
            <>
              <Send className="h-4 w-4" />
              发送
            </>
          )}
        </Button>
      </div>
      <p className="label-mono mt-2 text-[12px]">ENTER 发送 · SHIFT+ENTER 换行</p>
    </div>
  );
}
