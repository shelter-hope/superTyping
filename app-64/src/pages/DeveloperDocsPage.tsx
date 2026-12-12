// 开放接口开发者文档（公开页）：说明 API Key 认证、端点参数、响应字段、限流配额与错误码。
// 内容必须与网关 OpenApiKeyFilter / OpenApiScopes 及两个开放控制器保持一致，接口变更时同步本页。
import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';

const BASE_URL = 'http://localhost:8080';

interface ErrorRow {
  status: string;
  scene: string;
}

const ERROR_ROWS: ErrorRow[] = [
  { status: '401', scene: '缺少密钥、密钥无效、已过期或已吊销' },
  { status: '403', scene: '密钥权限范围（scope）不足' },
  { status: '404', scene: '访问了未登记的开放路径' },
  { status: '429', scene: '单密钥频率超限，或当日配额已用尽' },
  { status: '503', scene: '鉴权服务不可用（fail-closed，不放行请求）' },
];

/** 代码示例块：统一等宽字体与横向滚动，避免长 JSON 撑破窄屏。 */
function CodeBlock({ children }: { children: string }) {
  return (
    <pre className="mt-3 overflow-x-auto border border-border bg-muted/30 p-4 font-mono text-[12px] leading-6">
      <code>{children}</code>
    </pre>
  );
}

function Section({ id, eyebrow, title, children }: {
  id: string;
  eyebrow: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section id={id} className="scroll-mt-24 border-t border-border pt-8">
      <p className="label-mono text-[11px] text-muted-foreground">{eyebrow}</p>
      <h2 className="mt-2 font-serif text-[22px] leading-snug">{title}</h2>
      <div className="mt-4 space-y-4 text-[13.5px] leading-[1.9] text-muted-foreground">{children}</div>
    </section>
  );
}

export default function DeveloperDocsPage() {
  return (
    <article className="container max-w-3xl py-14">
      <p className="section-eyebrow">developers · open-api</p>
      <h1 className="mt-6 display-serif text-[clamp(2rem,4vw,2.8rem)] leading-[1.12]">开放接口文档</h1>
      <p className="mt-5 text-[13.5px] leading-[2] text-muted-foreground">
        键域开放读 API 供第三方以 API Key 只读集成排行榜与系统词库目录，不依赖用户登录态。
        所有接口为只读、JSON 返回，新增端点保持向后兼容。
      </p>
      <p className="mt-3 label-mono text-[12px] text-ink-tertiary">接口版本 v1 · 更新日期 2026-12-11</p>

      <div className="mt-10 space-y-8">
        <Section id="overview" eyebrow="01 · overview" title="接入概览">
          <p>
            统一入口为网关地址，本机默认为 <code className="font-mono">{BASE_URL}</code>，
            生产环境替换为实际域名。开放接口路径统一以
            <code className="mx-1 font-mono">/api/v1/open/</code> 开头。
          </p>
          <p>响应结构与站内接口一致：外层包含 <code className="font-mono">code</code>、<code className="font-mono">msg</code>、<code className="font-mono">data</code> 三个字段。</p>
          <CodeBlock>{`{
  "code": 200,
  "msg": "success",
  "data": []
}`}</CodeBlock>
        </Section>

        <Section id="key" eyebrow="02 · api key" title="密钥与权限范围">
          <p>
            密钥由超级管理员在「管理后台 → 开放 API Key」页签发，绑定到具体用户并可设置有效期与每日配额。
            密钥形如 <code className="font-mono">kd_...</code>，明文仅在创建后展示一次，服务端只保存哈希与前缀。
          </p>
          <table className="w-full border border-border text-left text-[13px]">
            <thead className="bg-muted/30">
              <tr>
                <th className="border-b border-border px-3 py-2 font-normal">scope</th>
                <th className="border-b border-border px-3 py-2 font-normal">可访问端点</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">leaderboard:read</code></td>
                <td className="border-b border-border px-3 py-2">排行榜只读</td>
              </tr>
              <tr>
                <td className="px-3 py-2"><code className="font-mono">dictionary:read</code></td>
                <td className="px-3 py-2">系统词库目录只读</td>
              </tr>
            </tbody>
          </table>
          <p>密钥吊销后对后续请求立即生效，不会缓存旧状态。</p>
        </Section>

        <Section id="auth" eyebrow="03 · authentication" title="认证方式">
          <p>
            每个请求在头部携带 <code className="font-mono">X-API-Key</code>。网关统一校验密钥与 scope 后转发，
            明文密钥不会透传给下游服务；不要把密钥写进前端页面或公开仓库。
          </p>
          <CodeBlock>{`curl "${BASE_URL}/api/v1/open/leaderboard?mode=endless&limit=10" \\
  -H "X-API-Key: kd_你的密钥"`}</CodeBlock>
        </Section>

        <Section id="endpoints" eyebrow="04 · endpoints" title="接口列表">
          <table className="w-full border border-border text-left text-[13px]">
            <thead className="bg-muted/30">
              <tr>
                <th className="border-b border-border px-3 py-2 font-normal">方法</th>
                <th className="border-b border-border px-3 py-2 font-normal">路径</th>
                <th className="border-b border-border px-3 py-2 font-normal">scope</th>
                <th className="border-b border-border px-3 py-2 font-normal">说明</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">GET</code></td>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">/api/v1/open/leaderboard</code></td>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">leaderboard:read</code></td>
                <td className="border-b border-border px-3 py-2">排行榜</td>
              </tr>
              <tr>
                <td className="px-3 py-2"><code className="font-mono">GET</code></td>
                <td className="px-3 py-2"><code className="font-mono">/api/v1/open/dictionaries</code></td>
                <td className="px-3 py-2"><code className="font-mono">dictionary:read</code></td>
                <td className="px-3 py-2">系统词库目录</td>
              </tr>
            </tbody>
          </table>
        </Section>

        <Section id="leaderboard" eyebrow="05 · leaderboard" title="GET /api/v1/open/leaderboard">
          <p>按模式与周期读取排行榜，每条为单个用户在该模式下的历史最佳单局（不限时间）。</p>
          <table className="w-full border border-border text-left text-[13px]">
            <thead className="bg-muted/30">
              <tr>
                <th className="border-b border-border px-3 py-2 font-normal">参数</th>
                <th className="border-b border-border px-3 py-2 font-normal">默认值</th>
                <th className="border-b border-border px-3 py-2 font-normal">说明</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">mode</code></td>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">endless</code></td>
                <td className="border-b border-border px-3 py-2">可选 <code className="font-mono">endless</code> / <code className="font-mono">dictionary</code> / <code className="font-mono">limit</code></td>
              </tr>
              <tr>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">period</code></td>
                <td className="border-b border-border px-3 py-2"><code className="font-mono">total</code></td>
                <td className="border-b border-border px-3 py-2">可选 <code className="font-mono">total</code> / <code className="font-mono">week</code> / <code className="font-mono">month</code></td>
              </tr>
              <tr>
                <td className="px-3 py-2"><code className="font-mono">limit</code></td>
                <td className="px-3 py-2"><code className="font-mono">50</code></td>
                <td className="px-3 py-2">1–100，越界自动收敛</td>
              </tr>
            </tbody>
          </table>
          <p>
            返回字段：<code className="font-mono">entryId</code>、<code className="font-mono">recordId</code>、
            <code className="font-mono">userId</code>、<code className="font-mono">username</code>、
            <code className="font-mono">nickname</code>、<code className="font-mono">avatar</code>、
            <code className="font-mono">gameMode</code>、<code className="font-mono">totalScore</code>、
            <code className="font-mono">roundNum</code>、<code className="font-mono">avgSpeed</code>、
            <code className="font-mono">peakSpeed</code>、<code className="font-mono">avgAccuracy</code>、
            <code className="font-mono">peakAccuracy</code>、<code className="font-mono">gameDuration</code>、
            <code className="font-mono">createTime</code>、<code className="font-mono">rank</code>。
          </p>
          <CodeBlock>{`{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "entryId": 101,
      "recordId": 2048,
      "userId": 7,
      "username": "test",
      "nickname": "练习者",
      "avatar": "",
      "gameMode": "endless",
      "totalScore": 1520,
      "roundNum": 24,
      "avgSpeed": 168.5,
      "peakSpeed": 212.0,
      "avgAccuracy": 0.973,
      "peakAccuracy": 0.99,
      "gameDuration": 185,
      "createTime": "2026-12-10T21:30:00.000+00:00",
      "rank": 1
    }
  ]
}`}</CodeBlock>
        </Section>

        <Section id="dictionaries" eyebrow="06 · dictionaries" title="GET /api/v1/open/dictionaries">
          <p>返回系统词库目录，包含公开下载地址；不包含任何用户自定义词库，无查询参数。</p>
          <p>
            返回字段：<code className="font-mono">dictId</code>、<code className="font-mono">name</code>、
            <code className="font-mono">description</code>、<code className="font-mono">wordCount</code>、
            <code className="font-mono">category</code>、<code className="font-mono">isActive</code>、
            <code className="font-mono">fileUrl</code>、<code className="font-mono">fileName</code>、
            <code className="font-mono">createTime</code>、<code className="font-mono">updateTime</code>。
          </p>
          <CodeBlock>{`{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "dictId": 3,
      "name": "常用汉字",
      "description": "高频汉字与词语",
      "wordCount": 1200,
      "category": "基础",
      "isActive": true,
      "fileUrl": "/api/v1/dictionary/system/3/download",
      "fileName": "common.txt",
      "createTime": "2026-11-01T08:00:00.000+00:00",
      "updateTime": "2026-12-01T09:20:00.000+00:00"
    }
  ]
}`}</CodeBlock>
        </Section>

        <Section id="limits" eyebrow="07 · rate limit" title="限流与每日配额">
          <p>
            网关按密钥对开放接口做固定窗口限流，默认 20 次/秒（部署方可调整）。超限直接返回 429，
            不会调用鉴权服务，也不消耗当日配额。
          </p>
          <p>
            每个密钥可单独设置每日调用上限，0 或留空表示不限。配额按 Asia/Shanghai 自然日统计，
            用尽后返回 429。限流与配额计数依赖 Redis，Redis 不可用时按可用性优先放行并记录告警。
          </p>
        </Section>

        <Section id="errors" eyebrow="08 · errors" title="错误码">
          <table className="w-full border border-border text-left text-[13px]">
            <thead className="bg-muted/30">
              <tr>
                <th className="border-b border-border px-3 py-2 font-normal">HTTP</th>
                <th className="border-b border-border px-3 py-2 font-normal">场景</th>
              </tr>
            </thead>
            <tbody>
              {ERROR_ROWS.map((row) => (
                <tr key={row.status}>
                  <td className="border-b border-border px-3 py-2 last:border-b-0"><code className="font-mono">{row.status}</code></td>
                  <td className="border-b border-border px-3 py-2 last:border-b-0">{row.scene}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p>错误响应同样使用统一结构，<code className="font-mono">data</code> 通常为空，可依据 HTTP 状态与 <code className="font-mono">msg</code> 区分原因。</p>
        </Section>
      </div>

      <div className="mt-12 flex flex-wrap items-center gap-4 border-t border-border pt-8 text-[12.5px]">
        <Link to="/" className="text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent">
          返回工作台
        </Link>
        <Link to="/legal/privacy" className="text-muted-foreground transition-colors hover:text-foreground">
          隐私政策
        </Link>
        <span className="text-muted-foreground">接口变更以本页与站内 API 文档为准</span>
      </div>
    </article>
  );
}
