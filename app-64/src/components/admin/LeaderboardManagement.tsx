// 排行榜条目管理：分页列表 + 用户/模式筛选，查询状态由 useAdminQuery 统一管理
import { formatNum } from '@/utils';
import { adminGetLeaderboardEntries } from '@/services/admin';
import type { LeaderboardEntry } from '@/types/database';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import { AdminDataTable, type AdminColumn } from '@/components/admin/AdminDataTable';
import { useAdminQuery } from '@/features/admin/useAdminQuery';
import { useToast } from '@/hooks/use-toast';
import { Search } from 'lucide-react';

interface LeaderboardFilters {
  userId: string;
  gameMode: string;
}

export default function LeaderboardManagement() {
  const { toast } = useToast();
  const { items, total, page, totalPages, loading, filters, setFilters, setPage, refresh } =
    useAdminQuery<LeaderboardEntry, LeaderboardFilters>({
      fetcher: ({ page, pageSize, filters }) => {
        const uid = filters.userId.trim();
        const uidNum = uid ? Number(uid) : undefined;
        return adminGetLeaderboardEntries({
          page,
          pageSize,
          userId: uidNum && !Number.isNaN(uidNum) ? uidNum : undefined,
          gameMode: filters.gameMode === 'all' ? undefined : filters.gameMode,
        });
      },
      initialFilters: { userId: '', gameMode: 'all' },
      onError: (e) =>
        toast({
          title: '加载排行榜失败',
          description: e instanceof Error ? e.message : '未知错误',
          variant: 'destructive',
        }),
    });

  const columns: AdminColumn<LeaderboardEntry>[] = [
    {
      key: 'user',
      header: '用户',
      cell: (e) => (
        <div className="flex flex-col">
          <span className="font-medium">{e.nickname || e.username}</span>
          <span className="text-xs text-muted-foreground">ID: {e.userId}</span>
        </div>
      ),
    },
    { key: 'gameMode', header: '模式', cell: (e) => e.gameMode },
    { key: 'totalScore', header: '分数', cell: (e) => <span className="font-medium">{e.totalScore}</span> },
    { key: 'roundNum', header: '轮数', cell: (e) => e.roundNum },
    { key: 'avgSpeed', header: '平均速度', cell: (e) => formatNum(e.avgSpeed) },
    { key: 'avgAccuracy', header: '平均准确率', cell: (e) => `${formatNum(e.avgAccuracy)}%` },
    { key: 'rank', header: '名次', cell: (e) => e.rank },
    {
      key: 'createTime',
      header: '时间',
      cell: (e) => (e.createTime ? new Date(e.createTime).toLocaleString() : '-'),
    },
  ];

  return (
    <Card>
      <CardHeader>
        <CardTitle>排行榜条目管理</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="flex flex-wrap gap-2">
          <Input
            className="max-w-xs"
            placeholder="按用户 ID 搜索..."
            value={filters.userId}
            onChange={(e) => setFilters({ ...filters, userId: e.target.value })}
            onKeyDown={(e) => e.key === 'Enter' && refresh(1)}
          />
          <Select
            value={filters.gameMode}
            onValueChange={(v) => setFilters({ ...filters, gameMode: v })}
          >
            <SelectTrigger className="w-40">
              <SelectValue placeholder="全部模式" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="all">全部模式</SelectItem>
              <SelectItem value="ENDLESS_ADAPT">无尽适应</SelectItem>
              <SelectItem value="WORD_SOURCE">词源界定</SelectItem>
              <SelectItem value="LIMIT_TIME">限时冲刺</SelectItem>
            </SelectContent>
          </Select>
          <Button onClick={() => refresh(1)}>
            <Search className="mr-1 w-4 h-4" />
            搜索
          </Button>
        </div>

        <AdminDataTable
          columns={columns}
          rows={items}
          rowKey={(e) => e.entryId ?? `${e.userId}-${e.recordId}`}
          loading={loading}
          emptyText="暂无数据"
          pagination={{ page, totalPages, total, onPageChange: setPage }}
        />
      </CardContent>
    </Card>
  );
}
