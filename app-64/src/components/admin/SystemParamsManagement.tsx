// 系统参数管理：分页列表 + 参数名筛选，查询状态由 useAdminQuery 统一管理
import { adminGetSystemParams } from '@/services/admin';
import type { SystemParam } from '@/types/database';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { AdminDataTable, type AdminColumn } from '@/components/admin/AdminDataTable';
import { useAdminQuery } from '@/features/admin/useAdminQuery';
import { Search } from 'lucide-react';
import { useToast } from '@/hooks/use-toast';

export default function SystemParamsManagement() {
  const { toast } = useToast();
  const { items, total, page, totalPages, loading, filters, setFilters, setPage, refresh } =
    useAdminQuery<SystemParam, { paramName: string }>({
      fetcher: ({ page, pageSize, filters }) =>
        adminGetSystemParams({ page, pageSize, paramName: filters.paramName || undefined }),
      initialFilters: { paramName: '' },
      onError: (e) =>
        toast({
          title: '加载系统参数失败',
          description: e instanceof Error ? e.message : '未知错误',
          variant: 'destructive',
        }),
    });

  const columns: AdminColumn<SystemParam>[] = [
    {
      key: 'paramName',
      header: '名称',
      cell: (p) => <span className="font-mono text-xs">{p.paramName}</span>,
    },
    {
      key: 'paramValue',
      header: '值',
      cell: (p) => (
        <span className="max-w-[240px] truncate font-mono text-xs">{p.paramValue}</span>
      ),
    },
    { key: 'paramType', header: '类型', cell: (p) => p.paramType || '-' },
    {
      key: 'description',
      header: '说明',
      cell: (p) => <span className="max-w-[260px] truncate">{p.description || '-'}</span>,
    },
    { key: 'isSystem', header: '系统参数', cell: (p) => (p.isSystem ? '是' : '否') },
    { key: 'isActive', header: '启用', cell: (p) => (p.isActive ? '是' : '否') },
  ];

  return (
    <Card>
      <CardHeader>
        <CardTitle>系统参数管理</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="flex gap-2">
          <Input
            placeholder="按参数名搜索..."
            value={filters.paramName}
            onChange={(e) => setFilters({ paramName: e.target.value })}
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
          rowKey={(p) => p.paramId}
          loading={loading}
          emptyText="暂无数据"
          pagination={{ page, totalPages, total, onPageChange: setPage }}
        />
      </CardContent>
    </Card>
  );
}
