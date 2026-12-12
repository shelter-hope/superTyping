/**
 * 消息转发对话框：选择好友（单聊）或群聊作为转发目标。
 * 转发语义与后端一致：复制为新消息（他人附件元数据行复制），撤回/系统消息不可转发。
 */
import { useEffect, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs';
import type { FriendResponseDTO, GroupDTO, MessageDTO } from '@/types/database';
import { forwardMessage, getMyGroups } from '@/services/im';
import { getFriendList } from '@/services/friends';
import { previewText } from './messageMerge';

export function ForwardDialog({
  message,
  open,
  onOpenChange,
  onForwarded,
}: {
  message: MessageDTO | null;
  open: boolean;
  onOpenChange: (v: boolean) => void;
  onForwarded: () => void;
}) {
  const [friends, setFriends] = useState<FriendResponseDTO[]>([]);
  const [groups, setGroups] = useState<GroupDTO[]>([]);
  const [loading, setLoading] = useState(false);
  const [forwarding, setForwarding] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!open) return;
    setLoading(true);
    setError('');
    Promise.all([getFriendList(), getMyGroups()])
      .then(([friendList, groupList]) => {
        setFriends(friendList);
        setGroups(groupList);
      })
      .catch(() => setError('无法加载好友与群聊列表'))
      .finally(() => setLoading(false));
  }, [open]);

  async function forward(targetUserId?: number, targetGroupId?: number) {
    if (!message || message.id < 0) return;
    setForwarding(true);
    try {
      await forwardMessage(message.id, targetUserId, targetGroupId);
      onOpenChange(false);
      onForwarded();
    } catch (e) {
      setError(e instanceof Error ? e.message : '转发失败，请稍后重试');
    } finally {
      setForwarding(false);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="rounded-none border-border bg-background sm:max-w-[420px]">
        <DialogHeader>
          <DialogTitle className="font-serif">转发消息</DialogTitle>
          <DialogDescription className="text-[12px] text-muted-foreground">
            {message?.id && message.id < 0
              ? '请等待消息发送成功后再转发。'
              : message
                ? previewText(message).slice(0, 40)
                : ''}
          </DialogDescription>
        </DialogHeader>

        {message && message.id < 0 ? null : loading ? (
          <div className="flex justify-center py-8">
            <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          </div>
        ) : (
          <Tabs defaultValue="friends" className="w-full">
            <TabsList className="h-auto w-full justify-start gap-6 rounded-none border-b border-border bg-transparent p-0">
              <TabsTrigger
                value="friends"
                className="h-auto rounded-none border-0 border-b-2 border-transparent px-0 pb-2 shadow-none data-[state=active]:border-foreground data-[state=active]:shadow-none"
              >
                好友 {friends.length > 0 && <span className="mono-num ml-1 text-[12px]">{friends.length}</span>}
              </TabsTrigger>
              <TabsTrigger
                value="groups"
                className="h-auto rounded-none border-0 border-b-2 border-transparent px-0 pb-2 shadow-none data-[state=active]:border-foreground data-[state=active]:shadow-none"
              >
                群聊 {groups.length > 0 && <span className="mono-num ml-1 text-[12px]">{groups.length}</span>}
              </TabsTrigger>
            </TabsList>
            <TabsContent value="friends" className="mt-0">
              <TargetList
                empty={friends.length === 0 ? '暂无好友' : ''}
                items={friends.map((f) => ({
                  key: f.userId,
                  title: f.username,
                  onClick: () => forward(f.userId),
                }))}
                disabled={forwarding}
              />
            </TabsContent>
            <TabsContent value="groups" className="mt-0">
              <TargetList
                empty={groups.length === 0 ? '暂无群聊，先去创建一个。' : ''}
                items={groups.map((g) => ({
                  key: g.id,
                  title: g.name,
                  onClick: () => forward(undefined, g.id),
                }))}
                disabled={forwarding}
              />
            </TabsContent>
          </Tabs>
        )}

        {forwarding && <Loader2 className="mx-auto my-2 h-4 w-4 animate-spin text-muted-foreground" />}
        {error && <p className="pb-2 text-[12px] text-destructive">{error}</p>}
      </DialogContent>
    </Dialog>
  );
}

function TargetList({
  items,
  empty,
  disabled,
}: {
  items: { key: number; title: string; onClick: () => void }[];
  empty: string;
  disabled: boolean;
}) {
  if (empty) return <p className="py-8 text-center text-[12.5px] text-muted-foreground">{empty}</p>;
  return (
    <ul className="max-h-[280px] divide-y divide-border overflow-y-auto">
      {items.map((item) => (
        <li key={item.key}>
          <Button
            variant="ghost"
            disabled={disabled}
            onClick={item.onClick}
            className="flex w-full items-center justify-between rounded-none px-1 py-2.5 text-left text-[13px] font-normal hover:bg-muted/40"
          >
            <span className="truncate">{item.title}</span>
            <span className="label-mono shrink-0 text-[12px] text-muted-foreground">转发</span>
          </Button>
        </li>
      ))}
    </ul>
  );
}
