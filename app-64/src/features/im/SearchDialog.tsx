/**
 * 全局消息搜索对话框：关键词检索当前用户全部会话。
 * 点击结果跳转对应聊天页并以 ?msg=<id> 定位锚点消息（ChatPage 负责加载上下文与高亮）。
 */
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Loader2, Search } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { useAuth } from '@/contexts/AuthContext';
import type { MessageDTO } from '@/types/database';
import { searchMessages } from '@/services/social';
import { SOCIAL_PATHS } from '@/workbench/appPaths';
import { previewText } from './messageMerge';

export function SearchDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (v: boolean) => void }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [keyword, setKeyword] = useState('');
  const [results, setResults] = useState<MessageDTO[]>([]);
  const [searching, setSearching] = useState(false);
  const [searched, setSearched] = useState(false);
  const [error, setError] = useState('');

  async function run() {
    const kw = keyword.trim();
    if (!kw || searching) return;
    setSearching(true);
    setError('');
    try {
      setResults(await searchMessages(kw));
      setSearched(true);
    } catch {
      setError('搜索失败，请稍后再试');
    } finally {
      setSearching(false);
    }
  }

  function jump(m: MessageDTO) {
    onOpenChange(false);
    if (m.groupId) {
      navigate(`${SOCIAL_PATHS.groupChat(m.groupId)}?msg=${m.id}`);
    } else if (user) {
      const peerId = m.senderId === user.userId ? m.receiverId : m.senderId;
      navigate(`${SOCIAL_PATHS.chat(peerId)}?msg=${m.id}`);
    }
  }

  function formatTime(value?: string) {
    if (!value) return '';
    return new Date(value).toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' });
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="rounded-none border-border bg-background sm:max-w-[520px]">
        <DialogHeader>
          <DialogTitle className="font-serif">搜索消息</DialogTitle>
          <DialogDescription className="text-[12px] text-muted-foreground">
            在全部单聊与群聊中检索，点击结果跳转到原消息。
          </DialogDescription>
        </DialogHeader>

        <form
          className="flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            run();
          }}
        >
          <div className="relative flex-1">
            <Search className="absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-foreground" />
            <input
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              placeholder="输入关键词（≤50字）"
              maxLength={50}
              autoFocus
              className="h-10 w-full border border-border bg-background pl-9 pr-3 text-[13px] outline-none focus:ring-1 focus:ring-foreground/40"
            />
          </div>
          <Button type="submit" className="rounded-none" disabled={!keyword.trim() || searching}>
            {searching && <Loader2 className="mr-1 h-3 w-3 animate-spin" />}
            搜索
          </Button>
        </form>

        {error && <p className="text-[12px] text-destructive">{error}</p>}

        {searched && results.length === 0 && !searching && (
          <p className="py-8 text-center text-[12.5px] text-muted-foreground">没有找到包含「{keyword.trim()}」的消息。</p>
        )}
        {results.length > 0 && (
          <ul className="max-h-[320px] divide-y divide-border overflow-y-auto">
            {results.map((m) => (
              <li key={m.id}>
                <Button
                  variant="ghost"
                  onClick={() => jump(m)}
                  className="flex w-full flex-col items-start gap-1 rounded-none px-1 py-2.5 text-left hover:bg-muted/40"
                >
                  <span className="flex w-full items-baseline justify-between gap-3">
                    <span className="truncate text-[13px]">
                      {m.groupId ? (m.groupName ?? '群聊') : (m.senderId === user?.userId ? (m.receiverName ?? '对方') : (m.senderName ?? '对方'))}
                    </span>
                    <span className="label-mono shrink-0 text-[12px] text-muted-foreground">{formatTime(m.sendTime)}</span>
                  </span>
                  <span className="line-clamp-2 text-[12.5px] text-muted-foreground">{previewText(m)}</span>
                </Button>
              </li>
            ))}
          </ul>
        )}
      </DialogContent>
    </Dialog>
  );
}
