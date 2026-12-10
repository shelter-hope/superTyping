// 游戏记录管理：分页列表 + 用户/模式筛选 + 行内编辑与删除
import { formatNum } from '@/utils';
import { useState } from 'react';
import { adminGetGameRecords, adminUpdateGameRecord, adminDeleteGameRecord } from '@/services/admin';
import type { GameRecord, GameMode } from '@/types/database';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import { Label } from '@/components/ui/label';
import { AdminDataTable, type AdminColumn } from '@/components/admin/AdminDataTable';
import { useAdminQuery } from '@/features/admin/useAdminQuery';
import { useToast } from '@/hooks/use-toast';
import { Search, Edit, Trash2 } from 'lucide-react';

interface GameRecordFilters {
  searchTerm: string;
  gameMode: GameMode | 'all';
}

export default function GameRecordManagement() {
  const [editingRecord, setEditingRecord] = useState<GameRecord | null>(null);
  const [editForm, setEditForm] = useState({
    totalScore: 0,
    roundNum: 0,
    avgSpeed: 0,
    peakSpeed: 0,
    avgAccuracy: 0,
    peakAccuracy: 0,
  });
  const { toast } = useToast();

  const { items, total, page, totalPages, loading, filters, setFilters, setPage, refresh } =
    useAdminQuery<GameRecord, GameRecordFilters>({
      fetcher: async ({ page, pageSize, filters }) => {
        const userId = filters.searchTerm.trim() ? Number(filters.searchTerm.trim()) : undefined;
        // 服务层历史返回 { records, total }，在适配层归一为 AdminDataTable 需要的 items
        const result = await adminGetGameRecords(
          page,
          pageSize,
          Number.isFinite(userId) ? userId : undefined,
          filters.gameMode === 'all' ? undefined : filters.gameMode
        );
        return { items: result.records, total: result.total };
      },
      initialFilters: { searchTerm: '', gameMode: 'all' },
      onError: (error) =>
        toast({
          title: '加载失败',
          description: error instanceof Error ? error.message : '未知错误',
          variant: 'destructive',
        }),
    });

  function openEditDialog(record: GameRecord) {
    setEditingRecord(record);
    setEditForm({
      totalScore: record.totalScore,
      roundNum: record.roundNum,
      avgSpeed: record.avgSpeed,
      peakSpeed: record.peakSpeed,
      avgAccuracy: record.avgAccuracy,
      peakAccuracy: record.peakAccuracy,
    });
  }

  async function handleUpdateRecord() {
    if (!editingRecord) return;

    try {
      await adminUpdateGameRecord(editingRecord.recordId, editForm);
      toast({ title: '更新成功', description: '游戏记录已更新' });
      setEditingRecord(null);
      refresh();
    } catch (error) {
      toast({
        title: '更新失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  async function handleDeleteRecord(record: GameRecord) {
    try {
      await adminDeleteGameRecord(record.recordId);
      toast({ title: '删除成功', description: '游戏记录已删除' });
      refresh();
    } catch (error) {
      toast({
        title: '删除失败',
        description: error instanceof Error ? error.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  const columns: AdminColumn<GameRecord>[] = [
    {
      key: 'userId',
      header: '用户ID',
      cell: (record) => <span className="font-mono text-xs">{record.userId}</span>,
    },
    {
      key: 'gameMode',
      header: '模式',
      cell: (record) => (record.gameMode === 'endless' ? '无尽适应' : '词源界定'),
    },
    { key: 'totalScore', header: '分数', cell: (record) => <span className="font-medium">{record.totalScore}</span> },
    { key: 'roundNum', header: '轮数', cell: (record) => record.roundNum },
    { key: 'avgSpeed', header: '平均速度', cell: (record) => formatNum(record.avgSpeed) },
    { key: 'avgAccuracy', header: '平均准确率', cell: (record) => `${formatNum(record.avgAccuracy)}%` },
    {
      key: 'createTime',
      header: '时间',
      cell: (record) => (record.createTime ? new Date(record.createTime).toLocaleString() : '-'),
    },
    {
      key: 'actions',
      header: '操作',
      className: 'text-right',
      cell: (record) => (
        <div className="flex justify-end gap-2">
          <Button variant="ghost" size="sm" onClick={() => openEditDialog(record)}>
            <Edit className="w-4 h-4" />
          </Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="sm">
                <Trash2 className="w-4 h-4" />
              </Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>删除游戏记录</AlertDialogTitle>
                <AlertDialogDescription>确定要删除这条游戏记录吗？此操作不可恢复。</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>取消</AlertDialogCancel>
                <AlertDialogAction onClick={() => void handleDeleteRecord(record)}>删除</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      ),
    },
  ];

  return (
    <Card>
      <CardHeader>
        <CardTitle>游戏记录管理</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div className="flex gap-2">
          <Input
            placeholder="搜索用户ID..."
            value={filters.searchTerm}
            onChange={(e) => setFilters({ ...filters, searchTerm: e.target.value })}
            onKeyDown={(e) => e.key === 'Enter' && refresh(1)}
          />
          <Select
            value={filters.gameMode}
            onValueChange={(value) => setFilters({ ...filters, gameMode: value as GameMode | 'all' })}
          >
            <SelectTrigger className="w-40">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="all">全部模式</SelectItem>
              <SelectItem value="endless">无尽适应</SelectItem>
              <SelectItem value="dictionary">词源界定</SelectItem>
            </SelectContent>
          </Select>
          <Button onClick={() => refresh(1)}>
            <Search className="mr-2 w-4 h-4" />
            搜索
          </Button>
        </div>

        <AdminDataTable
          columns={columns}
          rows={items}
          rowKey={(record) => record.recordId}
          loading={loading}
          emptyText="暂无数据"
          pagination={{ page, totalPages, total, onPageChange: setPage }}
        />

        <Dialog open={!!editingRecord} onOpenChange={() => setEditingRecord(null)}>
          <DialogContent>
            <DialogHeader>
              <DialogTitle>编辑游戏记录</DialogTitle>
              <DialogDescription>修改游戏记录的数据</DialogDescription>
            </DialogHeader>
            <div className="grid grid-cols-2 gap-4">
              <div className="space-y-2">
                <Label htmlFor="totalScore">分数</Label>
                <Input
                  id="totalScore"
                  type="number"
                  value={editForm.totalScore}
                  onChange={(e) => setEditForm({ ...editForm, totalScore: Number(e.target.value) })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="roundNum">轮数</Label>
                <Input
                  id="roundNum"
                  type="number"
                  value={editForm.roundNum}
                  onChange={(e) => setEditForm({ ...editForm, roundNum: Number(e.target.value) })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="avgSpeed">平均速度</Label>
                <Input
                  id="avgSpeed"
                  type="number"
                  step="0.1"
                  value={editForm.avgSpeed}
                  onChange={(e) => setEditForm({ ...editForm, avgSpeed: Number(e.target.value) })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="peakSpeed">峰值速度</Label>
                <Input
                  id="peakSpeed"
                  type="number"
                  step="0.1"
                  value={editForm.peakSpeed}
                  onChange={(e) => setEditForm({ ...editForm, peakSpeed: Number(e.target.value) })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="avgAccuracy">平均准确率</Label>
                <Input
                  id="avgAccuracy"
                  type="number"
                  step="0.1"
                  value={editForm.avgAccuracy}
                  onChange={(e) => setEditForm({ ...editForm, avgAccuracy: Number(e.target.value) })}
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="peakAccuracy">峰值准确率</Label>
                <Input
                  id="peakAccuracy"
                  type="number"
                  step="0.1"
                  value={editForm.peakAccuracy}
                  onChange={(e) => setEditForm({ ...editForm, peakAccuracy: Number(e.target.value) })}
                />
              </div>
            </div>
            <DialogFooter>
              <Button variant="outline" onClick={() => setEditingRecord(null)}>
                取消
              </Button>
              <Button onClick={handleUpdateRecord}>保存</Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </CardContent>
    </Card>
  );
}
