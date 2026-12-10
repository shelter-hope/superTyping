// 字符统计总览：分页列表 + 用户/字符筛选，查询状态由 useAdminQuery 统一管理
import { adminGetCharacterStats } from '@/services/admin';
import type { CharacterStat } from '@/types/database';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { AdminDataTable, type AdminColumn } from '@/components/admin/AdminDataTable';
import { useAdminQuery } from '@/features/admin/useAdminQuery';
import { useToast } from '@/hooks/use-toast';
import { Search } from 'lucide-react';

interface CharacterStatFilters {
  userId: string;
  charType: string;
  charValue: string;
}

export default function CharacterStatsOverview() {
  const { toast } = useToast();
  const { items, total, page, totalPages, loading, filters, setFilters, setPage, refresh } =
    useAdminQuery<CharacterStat, CharacterStatFilters>({
      fetcher: ({ page, pageSize, filters }) => {
        const uid = filters.userId.trim();
        const uidNum = uid ? Number(uid) : undefined;
        return adminGetCharacterStats({
          page,
          pageSize,
          userId: uidNum && !Number.isNaN(uidNum) ? uidNum : undefined,
          charType: filters.charType || undefined,
          charValue: filters.charValue || undefined,
        });
      },
      initialFilters: { userId: '', charType: '', charValue: '' },
      onError: (e) =>
        toast({
          title: '加载字符统计失败',
          description: e instanceof Error ? e.message : '未知错误',
          variant: 'destructive',
        }),
    });

  const columns: AdminColumn<CharacterStat>[] = [
    { key: 'userId', header: '用户 ID', cell: (s) => <span className="font-mono text-xs">{s.userId}</span> },
    {
      key: 'charValue',
      header: '字符',
      cell: (s) => <span className="font-mono text-xs">{s.charValue}</span>,
    },
    { key: 'charType', header: '类型', cell: (s) => s.charType },
    { key: 'totalAttempts', header: '总尝试', cell: (s) => s.totalAttempts },
    { key: 'correctAttempts', header: '正确', cell: (s) => s.correctAttempts },
    { key: 'errorCount', header: '错误', cell: (s) => <span className="text-red-600">{s.errorCount}</span> },
    {
      key: 'averageAccuracy',
      header: '平均准确率',
      cell: (s) => (s.averageAccuracy != null ? `${s.averageAccuracy.toFixed(2)}%` : '-'),
    },
    {
      key: 'recentAccuracy',
      header: '最近准确率',
      cell: (s) => (s.recentAccuracy != null ? `${s.recentAccuracy.toFixed(2)}%` : '-'),
    },
  ];

  return (
    <Card>
      <CardHeader>
        <CardTitle>字符统计总览</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="flex flex-wrap gap-2">
          <Input
            className="max-w-[120px]"
            placeholder="用户 ID"
            value={filters.userId}
            onChange={(e) => setFilters({ ...filters, userId: e.target.value })}
            onKeyDown={(e) => e.key === 'Enter' && refresh(1)}
          />
          <Input
            className="max-w-[140px]"
            placeholder="字符类型，如 lower"
            value={filters.charType}
            onChange={(e) => setFilters({ ...filters, charType: e.target.value })}
            onKeyDown={(e) => e.key === 'Enter' && refresh(1)}
          />
          <Input
            className="max-w-[80px]"
            placeholder="字符"
            value={filters.charValue}
            onChange={(e) => setFilters({ ...filters, charValue: e.target.value })}
            onKeyDown={(e) => e.key === 'Enter' && refresh(1)}
          />
          <Button onClick={() => refresh(1)}>
            <Search className="mr-1 w-4 h-4" />
            搜索
          </Button>
        </div>

        <AdminDataTable
          columns={columns}
          rows={items}
          rowKey={(s) => s.statId}
          loading={loading}
          emptyText="暂无数据"
          pagination={{ page, totalPages, total, onPageChange: setPage }}
        />
      </CardContent>
    </Card>
  );
}
