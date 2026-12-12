// AI 用量与成本：按自然日/供应商/模型展示调用量、token 与预估费用，只读视图
import { useEffect, useState } from 'react';
import { adminGetAiUsage, type AiUsageDailyItem, type AiUsageSummary } from '@/services/admin';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table';
import { Loader2, RefreshCw } from 'lucide-react';

const RANGE_OPTIONS = [
  { value: '7', label: '最近 7 天' },
  { value: '30', label: '最近 30 天' },
];

function formatNumber(value: number): string {
  return value.toLocaleString('zh-CN');
}

/** 费用未知时区分「用量未知」与「未配置单价」，避免把两种缺失混成 0 元。 */
function formatCost(item: AiUsageDailyItem): string {
  if (item.estimatedCost !== null) {
    return `¥${item.estimatedCost.toFixed(4)}`;
  }
  if (item.unpricedCalls > 0) {
    return '未定价';
  }
  return '用量未知';
}

export default function AiUsageOverview() {
  const [days, setDays] = useState('7');
  const [refreshKey, setRefreshKey] = useState(0);
  const [summary, setSummary] = useState<AiUsageSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError(null);
    adminGetAiUsage(Number(days))
      .then((data) => {
        if (alive) setSummary(data);
      })
      .catch((e) => {
        if (alive) setError(e instanceof Error ? e.message : '加载失败');
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [days, refreshKey]);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-serif text-2xl">AI 用量与成本</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            按自然日聚合实际供应商调用；费用为按配置单价的预估，不等于供应商账单。
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Select value={days} onValueChange={setDays}>
            <SelectTrigger className="w-[140px]" aria-label="统计区间">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {RANGE_OPTIONS.map((option) => (
                <SelectItem key={option.value} value={option.value}>
                  {option.label}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          <Button
            variant="outline"
            size="icon"
            onClick={() => setRefreshKey((current) => current + 1)}
            disabled={loading}
            aria-label="刷新"
          >
            {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <RefreshCw className="h-4 w-4" />}
          </Button>
        </div>
      </div>

      {error ? (
        <Alert variant="destructive">
          <AlertTitle>加载失败</AlertTitle>
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      ) : null}

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <SummaryCell label="调用次数" value={summary ? formatNumber(summary.totalCalls) : '—'} />
        <SummaryCell
          label="降级次数"
          value={summary ? formatNumber(summary.totalCalls - summary.totalServedCalls) : '—'}
        />
        <SummaryCell
          label="用量未知"
          value={summary ? formatNumber(summary.totalUnknownUsageCalls) : '—'}
          hint="供应商未返回 token，无法计价"
        />
        <SummaryCell
          label="预估费用"
          value={
            summary?.totalEstimatedCost !== null && summary?.totalEstimatedCost !== undefined
              ? `¥${summary.totalEstimatedCost.toFixed(4)}`
              : '未定价'
          }
          hint={
            summary && summary.totalUnpricedCalls > 0
              ? `${formatNumber(summary.totalUnpricedCalls)} 次调用未配置单价`
              : undefined
          }
        />
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="text-base">按供应商 / 模型明细</CardTitle>
          <CardDescription>
            单价在 ai-svc 的 ai.llm.pricing 中按供应商配置（元 / 百万 token），未配置则不计算费用。
          </CardDescription>
        </CardHeader>
        <CardContent>
          {loading && !summary ? (
            <div className="flex justify-center py-10">
              <Loader2 className="h-6 w-6 animate-spin text-primary" />
            </div>
          ) : summary && summary.items.length > 0 ? (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>日期</TableHead>
                    <TableHead>供应商</TableHead>
                    <TableHead>模型</TableHead>
                    <TableHead className="text-right">调用</TableHead>
                    <TableHead className="text-right">降级</TableHead>
                    <TableHead className="text-right">用量未知</TableHead>
                    <TableHead className="text-right">未定价</TableHead>
                    <TableHead className="text-right">输入 tokens</TableHead>
                    <TableHead className="text-right">输出 tokens</TableHead>
                    <TableHead className="text-right">预估费用</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {summary.items.map((item) => (
                    <TableRow key={`${item.usageDay}-${item.provider}-${item.model ?? 'unknown'}`}>
                      <TableCell className="mono-num">{item.usageDay}</TableCell>
                      <TableCell>{item.provider}</TableCell>
                      <TableCell className="text-muted-foreground">{item.model ?? '—'}</TableCell>
                      <TableCell className="mono-num text-right">{formatNumber(item.calls)}</TableCell>
                      <TableCell className="mono-num text-right">
                        {formatNumber(item.calls - item.servedCalls)}
                      </TableCell>
                      <TableCell className="mono-num text-right">{formatNumber(item.unknownUsageCalls)}</TableCell>
                      <TableCell className="mono-num text-right">{formatNumber(item.unpricedCalls)}</TableCell>
                      <TableCell className="mono-num text-right">{formatNumber(item.inputTokens)}</TableCell>
                      <TableCell className="mono-num text-right">{formatNumber(item.outputTokens)}</TableCell>
                      <TableCell className="mono-num text-right">{formatCost(item)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          ) : (
            <p className="py-8 text-center text-sm text-muted-foreground">统计区间内暂无 AI 调用记录。</p>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

function SummaryCell({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <div className="border border-border px-5 py-4">
      <div className="label-mono text-muted-foreground">{label}</div>
      <div className="mono-num mt-2 text-2xl leading-none">{value}</div>
      {hint ? <p className="mt-2 text-xs text-muted-foreground">{hint}</p> : null}
    </div>
  );
}
