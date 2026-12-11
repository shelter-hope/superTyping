import type { ReactNode } from 'react';

/**
 * 页面三态（载入 / 空 / 错误）统一组件。
 * 页面只传文案与动作，组件负责一致的视觉与可访问性，避免各页各写一套。
 */

/** 载入态：等宽小标签 + 扫光细线 + 骨架行，不用转圈图标 */
export function LoadingState({ label = '载入中 · LOADING', rows = 3 }: { label?: string; rows?: number }) {
  return (
    <div className="mt-10" role="status" aria-live="polite">
      <div className="flex items-center gap-3">
        <span className="label-mono text-[12px]">{label}</span>
        <span className="block h-[1px] w-24 overflow-hidden bg-border">
          <span className="block h-full w-1/3 animate-loading-sweep bg-foreground" />
        </span>
      </div>
      <div className="mt-8 border-t border-border">
        {Array.from({ length: rows }, (_, row) => (
          <div key={row} className="h-10 border-b border-border" />
        ))}
      </div>
    </div>
  );
}

/** 空态：一句主文案，可选补充说明与操作 */
export function EmptyState({
  label,
  description,
  action,
}: {
  label: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <div className="mt-10 border-y border-border py-10 text-center">
      <p className="text-[13px] text-muted-foreground">{label}</p>
      {description ? <p className="mt-2 text-[12px] text-muted-foreground">{description}</p> : null}
      {action ? <div className="mt-4 flex justify-center">{action}</div> : null}
    </div>
  );
}

/** 错误态：主文案 + 可选错误详情 + 重试等操作 */
export function ErrorState({
  label = '加载失败',
  error,
  action,
}: {
  label?: string;
  error?: string;
  action?: ReactNode;
}) {
  return (
    <div className="mt-10 border-y border-border py-10 text-center" role="alert">
      <p className="text-[13px] text-muted-foreground">
        {label}
        {error ? `：${error}` : ''}
      </p>
      {action ? <div className="mt-4 flex justify-center">{action}</div> : null}
    </div>
  );
}
