// 开放读 API Key 管理：按用户签发/查看/吊销，供第三方只读集成使用（明文仅在创建时展示一次）
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  adminCreateApiKey,
  adminGetApiKeys,
  adminGetApiKeyUsage,
  adminRevokeApiKey,
} from '@/services/admin';
import type { ApiKeyCreated, ApiKeyEntry, ApiKeyUsagePoint } from '@/types/admin';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Badge } from '@/components/ui/badge';
import { Checkbox } from '@/components/ui/checkbox';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { useToast } from '@/hooks/use-toast';

const SCOPE_OPTIONS = [
  { value: 'leaderboard:read', label: '排行榜只读' },
  { value: 'dictionary:read', label: '系统词库只读' },
];

function formatTime(value?: string): string {
  return value ? new Date(value).toLocaleString() : '-';
}

export default function ApiKeyManagement() {
  const [userIdInput, setUserIdInput] = useState('');
  const [ownerId, setOwnerId] = useState<number | null>(null);
  const [items, setItems] = useState<ApiKeyEntry[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const pageSize = 20;
  const [loading, setLoading] = useState(false);

  const [name, setName] = useState('');
  const [scopes, setScopes] = useState<string[]>(SCOPE_OPTIONS.map((option) => option.value));
  const [expireDays, setExpireDays] = useState('');
  const [dailyQuota, setDailyQuota] = useState('');
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState<ApiKeyCreated | null>(null);
  const [usageTarget, setUsageTarget] = useState<ApiKeyEntry | null>(null);
  const [usagePoints, setUsagePoints] = useState<ApiKeyUsagePoint[]>([]);
  const [usageLoading, setUsageLoading] = useState(false);
  const { toast } = useToast();

  useEffect(() => {
    if (ownerId != null) void load(ownerId, 1);
    // 只在切换归属用户时重新拉取；翻页由按钮显式触发
  }, [ownerId]);

  async function load(targetUserId: number, targetPage: number) {
    setLoading(true);
    try {
      const result = await adminGetApiKeys({ userId: targetUserId, page: targetPage, pageSize });
      setItems(result.items || []);
      setTotal(result.total || 0);
      setPage(targetPage);
    } catch (e) {
      toast({
        title: '加载 API Key 失败',
        description: e instanceof Error ? e.message : '未知错误',
        variant: 'destructive',
      });
    } finally {
      setLoading(false);
    }
  }

  function handleSearch() {
    const id = Number(userIdInput.trim());
    if (!Number.isInteger(id) || id <= 0) {
      toast({ title: '请输入有效的用户 ID', variant: 'destructive' });
      return;
    }
    setOwnerId(id);
  }

  function toggleScope(scope: string, checked: boolean) {
    setScopes((current) => (checked ? [...current, scope] : current.filter((item) => item !== scope)));
  }

  async function handleCreate() {
    if (ownerId == null) {
      toast({ title: '请先按用户 ID 查询', variant: 'destructive' });
      return;
    }
    if (name.trim().length < 2) {
      toast({ title: '密钥名称至少 2 个字符', variant: 'destructive' });
      return;
    }
    if (scopes.length === 0) {
      toast({ title: '至少选择一个权限范围', variant: 'destructive' });
      return;
    }
    const days = expireDays.trim() ? Number(expireDays.trim()) : undefined;
    if (days !== undefined && (!Number.isInteger(days) || days < 1 || days > 365)) {
      toast({ title: '有效期需为 1–365 天', variant: 'destructive' });
      return;
    }
    const quota = dailyQuota.trim() ? Number(dailyQuota.trim()) : undefined;
    if (quota !== undefined && (!Number.isInteger(quota) || quota < 0 || quota > 10_000_000)) {
      toast({ title: '每日配额需为 0–10000000 的整数（0 表示不限）', variant: 'destructive' });
      return;
    }
    setCreating(true);
    try {
      const result = await adminCreateApiKey({
        userId: ownerId,
        name: name.trim(),
        scopes,
        expireDays: days,
        dailyQuota: quota,
      });
      setCreated(result);
      setName('');
      setExpireDays('');
      setDailyQuota('');
      await load(ownerId, 1);
    } catch (e) {
      toast({
        title: '签发失败',
        description: e instanceof Error ? e.message : '未知错误',
        variant: 'destructive',
      });
    } finally {
      setCreating(false);
    }
  }

  async function handleRevoke(id: number) {
    if (!window.confirm('确认吊销该密钥？吊销后第三方调用会立即收到 401，且不可恢复。')) return;
    try {
      await adminRevokeApiKey(id);
      toast({ title: '已吊销' });
      if (ownerId != null) await load(ownerId, page);
    } catch (e) {
      toast({
        title: '吊销失败',
        description: e instanceof Error ? e.message : '未知错误',
        variant: 'destructive',
      });
    }
  }

  async function copyKey() {
    if (!created) return;
    try {
      await navigator.clipboard.writeText(created.plainKey);
      toast({ title: '已复制到剪贴板' });
    } catch {
      toast({ title: '复制失败', description: '请手动选中密钥复制', variant: 'destructive' });
    }
  }

  async function openUsage(item: ApiKeyEntry) {
    setUsageTarget(item);
    setUsagePoints([]);
    setUsageLoading(true);
    try {
      setUsagePoints(await adminGetApiKeyUsage(item.id, 7));
    } catch (e) {
      toast({
        title: '加载调用量失败',
        description: e instanceof Error ? e.message : '未知错误',
        variant: 'destructive',
      });
    } finally {
      setUsageLoading(false);
    }
  }

  const totalPages = Math.max(1, Math.ceil(total / pageSize));

  return (
    <div className="space-y-6">
      <Card>
        <CardHeader>
          <CardTitle>签发 API Key</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <p className="text-sm text-muted-foreground">
            开放读接口位于 <code className="font-mono">/api/v1/open/**</code>，调用时在请求头携带
            <code className="mx-1 font-mono">X-API-Key</code>。密钥明文只在创建后显示一次，请立即保存。
            <Link
              to="/developers/open-api"
              target="_blank"
              rel="noreferrer"
              className="ml-1 underline decoration-accent decoration-2 underline-offset-4 hover:text-foreground"
            >
              查看接口文档
            </Link>
          </p>
          <div className="flex flex-wrap items-end gap-3">
            <div className="space-y-1">
              <Label htmlFor="api-key-owner">归属用户 ID</Label>
              <Input
                id="api-key-owner"
                className="w-40"
                inputMode="numeric"
                placeholder="如 7"
                value={userIdInput}
                onChange={(e) => setUserIdInput(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && handleSearch()}
              />
            </div>
            <Button variant="outline" onClick={handleSearch} disabled={loading}>
              查询该用户密钥
            </Button>
          </div>

          <div className="grid gap-4 md:grid-cols-3">
            <div className="space-y-1">
              <Label htmlFor="api-key-name">密钥名称</Label>
              <Input
                id="api-key-name"
                placeholder="如 数据看板集成"
                value={name}
                onChange={(e) => setName(e.target.value)}
                maxLength={64}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="api-key-expire">有效期（天，留空为长期）</Label>
              <Input
                id="api-key-expire"
                inputMode="numeric"
                placeholder="1–365"
                value={expireDays}
                onChange={(e) => setExpireDays(e.target.value)}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="api-key-quota">每日配额（次，留空或 0 不限）</Label>
              <Input
                id="api-key-quota"
                inputMode="numeric"
                placeholder="如 10000"
                value={dailyQuota}
                onChange={(e) => setDailyQuota(e.target.value)}
              />
            </div>
          </div>

          <fieldset className="space-y-2">
            <legend className="text-sm font-medium">权限范围</legend>
            <div className="flex flex-wrap gap-6">
              {SCOPE_OPTIONS.map((option) => (
                <label key={option.value} className="flex items-center gap-2 text-sm">
                  <Checkbox
                    checked={scopes.includes(option.value)}
                    onCheckedChange={(checked) => toggleScope(option.value, checked === true)}
                  />
                  <span>{option.label}</span>
                  <code className="text-xs text-muted-foreground">{option.value}</code>
                </label>
              ))}
            </div>
          </fieldset>

          <Button onClick={handleCreate} disabled={creating || ownerId == null}>
            {creating ? '签发中…' : '签发密钥'}
          </Button>

          {created ? (
            <div className="space-y-2 rounded-md border border-accent/40 bg-accent/5 p-4">
              <p className="text-sm font-medium">密钥已创建，仅显示这一次，请立即保存：</p>
              <code className="block break-all rounded bg-muted px-3 py-2 font-mono text-xs">
                {created.plainKey}
              </code>
              <div className="flex gap-2">
                <Button size="sm" onClick={copyKey}>复制</Button>
                <Button size="sm" variant="outline" onClick={() => setCreated(null)}>我已保存</Button>
              </div>
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>已签发密钥{ownerId != null ? `（用户 ${ownerId}）` : ''}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          {loading ? (
            <p className="py-6 text-center text-sm text-muted-foreground">加载中…</p>
          ) : ownerId == null ? (
            <p className="py-6 text-center text-sm text-muted-foreground">输入用户 ID 后查询</p>
          ) : (
            <>
              <div className="rounded-md border">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>名称</TableHead>
                      <TableHead>前缀</TableHead>
                      <TableHead>权限</TableHead>
                      <TableHead>每日配额</TableHead>
                      <TableHead>状态</TableHead>
                      <TableHead>最近使用</TableHead>
                      <TableHead>过期时间</TableHead>
                      <TableHead>创建时间</TableHead>
                      <TableHead>调用量</TableHead>
                      <TableHead className="text-right">操作</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {items.map((item) => (
                      <TableRow key={item.id}>
                        <TableCell>{item.name}</TableCell>
                        <TableCell className="font-mono text-xs">{item.keyPrefix}…</TableCell>
                        <TableCell className="font-mono text-xs">{item.scopes.join(', ')}</TableCell>
                        <TableCell className="whitespace-nowrap text-xs">
                          {item.dailyQuota && item.dailyQuota > 0 ? `${item.dailyQuota} 次/日` : '不限'}
                        </TableCell>
                        <TableCell>
                          <Badge variant={item.status === 1 ? 'default' : 'secondary'}>
                            {item.status === 1 ? '启用' : '已吊销'}
                          </Badge>
                        </TableCell>
                        <TableCell className="whitespace-nowrap text-xs">{formatTime(item.lastUsedAt)}</TableCell>
                        <TableCell className="whitespace-nowrap text-xs">
                          {item.expireTime ? formatTime(item.expireTime) : '长期'}
                        </TableCell>
                        <TableCell className="whitespace-nowrap text-xs">{formatTime(item.createTime)}</TableCell>
                        <TableCell className="whitespace-nowrap text-xs">
                          <div>今日 {item.todayCalls ?? 0}</div>
                          <div className="text-muted-foreground">7 天 {item.last7dCalls ?? 0}</div>
                          <Button
                            size="sm"
                            variant="link"
                            className="h-auto p-0 text-xs"
                            onClick={() => openUsage(item)}
                          >
                            明细
                          </Button>
                        </TableCell>
                        <TableCell className="text-right">
                          <Button
                            size="sm"
                            variant="outline"
                            disabled={item.status !== 1}
                            onClick={() => handleRevoke(item.id)}
                          >
                            吊销
                          </Button>
                        </TableCell>
                      </TableRow>
                    ))}
                    {items.length === 0 ? (
                      <TableRow>
                        <TableCell colSpan={10} className="py-6 text-center text-muted-foreground">
                          该用户尚未签发密钥
                        </TableCell>
                      </TableRow>
                    ) : null}
                  </TableBody>
                </Table>
              </div>
              {usageTarget ? (
                <div className="rounded-md border p-4">
                  <div className="flex items-center justify-between">
                    <p className="text-sm font-medium">
                      「{usageTarget.name}」近 7 天调用量（Asia/Shanghai 自然日）
                    </p>
                    <Button size="sm" variant="outline" onClick={() => setUsageTarget(null)}>
                      关闭
                    </Button>
                  </div>
                  {usageLoading ? (
                    <p className="py-4 text-center text-sm text-muted-foreground">加载中…</p>
                  ) : usagePoints.length === 0 ? (
                    <p className="py-4 text-center text-sm text-muted-foreground">暂无调用记录</p>
                  ) : (
                    <ul className="mt-2 grid gap-1 text-sm">
                      {usagePoints.map((point) => (
                        <li key={point.date} className="flex items-center justify-between">
                          <span className="text-muted-foreground">{point.date}</span>
                          <span className="font-mono">{point.calls} 次</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              ) : null}
              <div className="flex items-center justify-between">
                <div className="text-sm text-muted-foreground">
                  共 {total} 条，第 {page} / {totalPages} 页
                </div>
                <div className="flex gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={page === 1}
                    onClick={() => ownerId != null && load(ownerId, page - 1)}
                  >
                    上一页
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={page === totalPages}
                    onClick={() => ownerId != null && load(ownerId, page + 1)}
                  >
                    下一页
                  </Button>
                </div>
              </div>
            </>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
