/**
 * 添加好友弹窗：搜索用户名/昵称并发送好友请求。
 * 从好友页抽出共用，消息中心也能直接添加入口，避免"添加好友"只在二级页面可达。
 */
import { useState } from 'react';
import { Loader2, Search, UserPlus } from 'lucide-react';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { ScrollArea } from '@/components/ui/scroll-area';
import SquareAvatar from '@/components/profile/SquareAvatar';
import { useToast } from '@/hooks/use-toast';
import type { FriendResponseDTO } from '@/types/database';
import { searchUsers, sendFriendRequest } from '@/services/friends';

interface AddFriendDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  /** 请求发送成功后的回调，调用方可用于刷新列表 */
  onSent?: () => void;
}

export function AddFriendDialog({ open, onOpenChange, onSent }: AddFriendDialogProps) {
  const { toast } = useToast();
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<FriendResponseDTO[]>([]);
  const [searching, setSearching] = useState(false);
  const [requestMessage, setRequestMessage] = useState('');

  function reset() {
    setQuery('');
    setResults([]);
    setRequestMessage('');
  }

  function handleOpenChange(next: boolean) {
    if (!next) reset();
    onOpenChange(next);
  }

  async function handleSearch() {
    if (!query.trim()) return;
    setSearching(true);
    try {
      setResults(await searchUsers(query));
    } catch (error) {
      console.error('搜索用户失败:', error);
      toast({ title: '搜索失败', description: '无法搜索用户', variant: 'destructive' });
    } finally {
      setSearching(false);
    }
  }

  async function handleSend(toUserId: number) {
    try {
      await sendFriendRequest(toUserId, requestMessage);
      toast({ title: '好友请求已发送', description: '等待对方确认' });
      reset();
      onOpenChange(false);
      onSent?.();
    } catch (error) {
      const message = error instanceof Error ? error.message : '无法发送好友请求';
      console.error('发送好友请求失败:', error);
      // 后端重复申请返回含 exist 的错误，单独提示避免与网络失败混淆
      if (message.includes('exist')) {
        toast({ title: '已发送过请求', description: '请等待对方回应' });
      } else {
        toast({ title: '发送失败', description: message, variant: 'destructive' });
      }
    }
  }

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>添加好友</DialogTitle>
          <DialogDescription>搜索用户名或昵称来添加好友</DialogDescription>
        </DialogHeader>
        <div className="space-y-5">
          <div className="flex gap-2">
            <Input
              placeholder="输入用户名或昵称"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && handleSearch()}
            />
            <Button variant="outline" onClick={handleSearch} disabled={searching}>
              {searching ? <Loader2 className="h-4 w-4 animate-spin" /> : <Search className="h-4 w-4" />}
              搜索
            </Button>
          </div>

          <div>
            <p className="label-mono text-[12px]">结果 · RESULTS</p>
            {results.length === 0 ? (
              <p className="mt-2 border-y border-border py-8 text-[13px] text-muted-foreground">
                {query ? '没有找到匹配的用户。' : '输入关键词后回车搜索。'}
              </p>
            ) : (
              <ScrollArea className="mt-2 h-[240px] border-y border-border">
                <ul className="motion-stagger divide-y divide-border">
                  {results.map((result) => (
                    <li key={result.userId ?? result.id} className="flex items-center gap-3 py-3">
                      <SquareAvatar name={result.username} size="sm" />
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-serif text-[14px]">{result.username}</p>
                        <p className="mono-num mt-0.5 text-[12px] text-muted-foreground">
                          UID {result.userId ?? result.id}
                        </p>
                      </div>
                      <Button
                        size="sm"
                        onClick={() => handleSend(result.userId ?? result.id)}
                      >
                        <UserPlus className="h-3.5 w-3.5" />
                        添加
                      </Button>
                    </li>
                  ))}
                </ul>
              </ScrollArea>
            )}
          </div>

          <div>
            <label
              htmlFor="friend-request-message"
              className="label-mono mb-2 block text-[12px]"
            >
              附加消息 · OPTIONAL
            </label>
            <Textarea
              id="friend-request-message"
              className="min-h-[72px] resize-none rounded-none border-border bg-transparent text-[13px]"
              placeholder="向对方介绍一下自己…"
              value={requestMessage}
              maxLength={200}
              onChange={(e) => setRequestMessage(e.target.value)}
              rows={3}
            />
            <p className="mono-num mt-1 text-right text-[12px] text-muted-foreground">
              {requestMessage.length} / 200
            </p>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}
