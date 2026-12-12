// 系统公告 / 通知管理：发布公告（全员或指定用户），查看与删除已发送的通知
import { useState } from 'react';
import { adminDeleteNotification, adminGetSystemNotifications, adminPublishNotification } from '@/services/admin';
import type { SystemNotification } from '@/types/database';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { Label } from '@/components/ui/label';
import { AdminDataTable, type AdminColumn } from '@/components/admin/AdminDataTable';
import { useAdminQuery } from '@/features/admin/useAdminQuery';
import { NOTIFICATION_TYPE_NAMES } from '@/features/im/notificationTypes';
import { Loader2, Search, Send, Trash2 } from 'lucide-react';
import { useToast } from '@/hooks/use-toast';


export default function NotificationManagement({ readOnly = false }: { readOnly?: boolean }) {
  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [targetUserId, setTargetUserId] = useState('');
  const [publishing, setPublishing] = useState(false);
  const [filterUserId, setFilterUserId] = useState('');
  const { toast } = useToast();

  // 筛选为提交式：输入框只改本地值，点搜索/回车才写入查询并回到第一页
  const { items, total, page, totalPages, loading, setPage, refresh } = useAdminQuery<
    SystemNotification,
    { userId: string }
  >({
    fetcher: ({ page, pageSize, filters }) =>
      adminGetSystemNotifications({
        page,
        pageSize,
        userId: filters.userId.trim() ? Number(filters.userId.trim()) : undefined,
      }),
    initialFilters: { userId: '' },
    auto: false,
    onError: (e) =>
      toast({ title: '加载通知失败', description: e instanceof Error ? e.message : '未知错误', variant: 'destructive' }),
  });

  async function handlePublish() {
    const uid = targetUserId.trim();
    if (uid && (!Number.isInteger(Number(uid)) || Number(uid) < 1)) {
      toast({ title: '用户 ID 须为正整数', variant: 'destructive' });
      return;
    }
    const scope = uid ? `用户 ${uid}` : '全部用户';
    if (!confirm(`确定向${scope}发布公告「${title.trim()}」吗？`)) return;

    setPublishing(true);
    try {
      const count = await adminPublishNotification({
        title: title.trim(),
        content: content.trim(),
        userId: uid ? Number(uid) : undefined,
      });
      toast({ title: '发布成功', description: `已发送给 ${count} 位用户` });
      setTitle('');
      setContent('');
      setTargetUserId('');
      refresh(1);
    } catch (e) {
      toast({ title: '发布失败', description: e instanceof Error ? e.message : '未知错误', variant: 'destructive' });
    } finally {
      setPublishing(false);
    }
  }

  async function handleDelete(n: SystemNotification) {
    if (!confirm(`确定删除发给用户 ${n.userId} 的通知「${n.notificationTitle}」吗？`)) return;
    try {
      await adminDeleteNotification(n.id);
      refresh();
    } catch (e) {
      toast({ title: '删除失败', description: e instanceof Error ? e.message : '未知错误', variant: 'destructive' });
    }
  }

  const columns: AdminColumn<SystemNotification>[] = [
    {
      key: 'userId',
      header: '接收用户',
      cell: (n) => <span className="font-mono text-xs">{n.userId}</span>,
    },
    {
      key: 'notificationType',
      header: '类型',
      cell: (n) => NOTIFICATION_TYPE_NAMES[n.notificationType] ?? n.notificationType,
    },
    { key: 'notificationTitle', header: '标题', cell: (n) => <span className="font-medium">{n.notificationTitle}</span> },
    {
      key: 'notificationContent',
      header: '内容',
      cell: (n) => <span className="max-w-[280px] truncate">{n.notificationContent}</span>,
    },
    { key: 'isRead', header: '已读', cell: (n) => (n.isRead ? '是' : '否') },
    {
      key: 'sendTime',
      header: '发送时间',
      cell: (n) => (n.sendTime ? new Date(n.sendTime).toLocaleString() : '-'),
    },
    {
      key: 'actions',
      header: '操作',
      className: 'text-right',
      cell: (n) => (
        <Button variant="ghost" size="sm" onClick={() => handleDelete(n)} disabled={readOnly}>
          <Trash2 className="w-4 h-4" />
        </Button>
      ),
    },
  ];

  const canPublish = title.trim().length > 0 && content.trim().length > 0 && !publishing;

  return (
    <div className="space-y-6">
      <Card>
        <CardHeader>
          <CardTitle>发布系统公告</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="notice-title">标题</Label>
            <Input id="notice-title" value={title} maxLength={100} onChange={(e) => setTitle(e.target.value)} />
          </div>
          <div className="space-y-2">
            <Label htmlFor="notice-content">内容</Label>
            <Textarea
              id="notice-content"
              value={content}
              maxLength={500}
              className="min-h-[100px]"
              onChange={(e) => setContent(e.target.value)}
            />
            <p className="text-right text-xs text-muted-foreground">{content.length} / 500</p>
          </div>
          <div className="space-y-2">
            <Label htmlFor="notice-user">接收用户 ID（留空发给全部用户）</Label>
            <Input
              id="notice-user"
              value={targetUserId}
              placeholder="全部用户"
              onChange={(e) => setTargetUserId(e.target.value)}
            />
          </div>
          <Button onClick={handlePublish} disabled={!canPublish || readOnly}>
            {publishing ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <Send className="mr-2 h-4 w-4" />}
            发布
          </Button>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>已发送通知</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="flex gap-2">
            <Input
              placeholder="按接收用户 ID 筛选..."
              value={filterUserId}
              onChange={(e) => setFilterUserId(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && refresh(1, { userId: filterUserId })}
            />
            <Button onClick={() => refresh(1, { userId: filterUserId })}>
              <Search className="mr-1 w-4 h-4" />
              搜索
            </Button>
          </div>

          <AdminDataTable
            columns={columns}
            rows={items}
            rowKey={(n) => n.id}
            loading={loading}
            emptyText="暂无通知"
            pagination={{
              page,
              totalPages,
              total,
              onPageChange: (next) => {
                setPage(next);
                refresh(next);
              },
            }}
          />
        </CardContent>
      </Card>
    </div>
  );
}
