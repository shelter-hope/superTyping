/**
 * 文明树页面：3D 时间轴 + 技术节点详情。
 *
 * 页面只负责数据加载、筛选与详情编排；3D 渲染与相机交互收敛在 CivScene，
 * 布局计算收敛在 features/civ/layout，符合「页面只编排」的约束。
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Compass,
  Loader2,
  Pause,
  Play,
  RotateCcw,
  Search,
  X,
} from 'lucide-react';

import { CivScene, type CivSceneHandle } from '@/components/civ/CivScene';
import { buildLayout, formatYear } from '@/features/civ/layout';
import { fetchCivTree, type CivNode, type CivTree } from '@/services/civ';

type LoadState =
  | { status: 'loading' }
  | { status: 'ready'; tree: CivTree }
  | { status: 'error'; message: string };

const MATERIAL_KIND_LABEL: Record<string, string> = {
  book: '书籍',
  paper: '论文',
  course: '课程',
  video: '视频',
  doc: '文档',
};

const ALL = 'all';

function nodeMatches(node: CivNode, keyword: string): boolean {
  const text = `${node.name} ${node.summary} ${node.principle} ${node.tags.join(' ')}`.toLowerCase();
  return text.includes(keyword.toLowerCase());
}

export default function CivPage() {
  const [state, setState] = useState<LoadState>({ status: 'loading' });
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [eraFilter, setEraFilter] = useState(ALL);
  const [domainFilter, setDomainFilter] = useState(ALL);
  const [query, setQuery] = useState('');
  const [autoRotate, setAutoRotate] = useState(true);
  const sceneRef = useRef<CivSceneHandle>(null);

  const load = useCallback(() => {
    setState({ status: 'loading' });
    fetchCivTree()
      .then((tree) => setState({ status: 'ready', tree }))
      .catch((error: unknown) => {
        setState({
          status: 'error',
          message: error instanceof Error ? error.message : '未知错误',
        });
      });
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const tree = state.status === 'ready' ? state.tree : null;
  const layout = useMemo(() => (tree ? buildLayout(tree) : null), [tree]);

  const eraById = useMemo(
    () => new Map((tree?.eras ?? []).map((era) => [era.id, era])),
    [tree],
  );
  const domainById = useMemo(
    () => new Map((tree?.domains ?? []).map((domain) => [domain.id, domain])),
    [tree],
  );

  const visibleIds = useMemo(() => {
    if (!tree || (eraFilter === ALL && domainFilter === ALL)) return null;
    return new Set(
      tree.nodes
        .filter((node) => eraFilter === ALL || node.eraId === eraFilter)
        .filter((node) => domainFilter === ALL || node.domainId === domainFilter)
        .map((node) => node.id),
    );
  }, [tree, eraFilter, domainFilter]);

  const selectedNode = useMemo(
    () => (tree && selectedId ? tree.nodes.find((node) => node.id === selectedId) ?? null : null),
    [tree, selectedId],
  );

  const children = useMemo(
    () => (tree && selectedNode ? tree.nodes.filter((node) => node.parentId === selectedNode.id) : []),
    [tree, selectedNode],
  );

  const parent = useMemo(() => {
    if (!tree || !selectedNode?.parentId) return null;
    return tree.nodes.find((node) => node.id === selectedNode.parentId) ?? null;
  }, [tree, selectedNode]);

  const prerequisites = useMemo(() => {
    if (!tree || !selectedNode) return [];
    return (selectedNode.prerequisiteIds ?? [])
      .map((id) => tree.nodes.find((node) => node.id === id))
      .filter((node): node is CivNode => Boolean(node));
  }, [tree, selectedNode]);

  const searchResults = useMemo(() => {
    const keyword = query.trim();
    if (!tree || keyword.length === 0) return [];
    return tree.nodes.filter((node) => nodeMatches(node, keyword)).slice(0, 8);
  }, [tree, query]);

  const handleSelect = useCallback((id: string | null) => {
    setSelectedId(id);
    if (id) sceneRef.current?.focusNode(id);
  }, []);

  const handleSearchPick = (node: CivNode) => {
    setQuery('');
    handleSelect(node.id);
  };

  const resetFilters = () => {
    setEraFilter(ALL);
    setDomainFilter(ALL);
    setQuery('');
  };

  return (
    <div className="relative h-[calc(100dvh-60px)] min-h-[540px] w-full overflow-hidden bg-[#05070d] text-slate-100">
      {layout ? (
        <CivScene
          ref={sceneRef}
          layout={layout}
          selectedId={selectedId}
          visibleIds={visibleIds}
          autoRotate={autoRotate}
          onSelect={handleSelect}
        />
      ) : null}

      {state.status === 'loading' ? (
        <div className="absolute inset-0 z-20 grid place-items-center bg-[#05070d]">
          <div className="flex items-center gap-3 text-sm text-slate-400">
            <Loader2 className="h-5 w-5 animate-spin" aria-hidden />
            正在展开文明时间轴…
          </div>
        </div>
      ) : null}

      {state.status === 'error' ? (
        <div className="absolute inset-0 z-20 grid place-items-center bg-[#05070d] px-6">
          <div className="max-w-md text-center">
            <p className="font-serif text-lg text-slate-100">文明树暂时无法展开</p>
            <p className="mt-2 text-sm text-slate-400">{state.message}</p>
            <button
              type="button"
              onClick={load}
              className="mt-5 rounded-full border border-white/15 bg-white/5 px-5 py-2 text-sm text-slate-200 transition hover:bg-white/10"
            >
              重新加载
            </button>
          </div>
        </div>
      ) : null}

      {state.status === 'ready' ? (
        <>
          {/* 标题与筛选 */}
          <div className="pointer-events-none absolute inset-x-3 top-3 z-10 flex flex-wrap items-start justify-between gap-3 sm:inset-x-4 sm:top-4">
            <div className="pointer-events-auto rounded-2xl border border-white/10 bg-black/45 px-4 py-3 backdrop-blur-md">
              <p className="text-[10px] tracking-[0.32em] text-cyan-200/70">CIVILIZATION TREE</p>
              <h1 className="mt-1 font-serif text-xl leading-none sm:text-2xl">文明树</h1>
              <p className="mt-2 text-[11px] text-slate-400">
                3D 技术文明时间轴 · 从用火到星际 · {state.tree.nodes.length} 个关键节点
              </p>
            </div>

            <div className="pointer-events-auto flex w-full max-w-xl flex-col gap-2 rounded-2xl border border-white/10 bg-black/45 p-2 backdrop-blur-md sm:w-auto sm:flex-row sm:items-center">
              <div className="relative flex-1 sm:w-64 sm:flex-none">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" aria-hidden />
                <input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  placeholder="搜索技术、原理或标签"
                  aria-label="搜索文明树节点"
                  className="h-9 w-full rounded-xl border border-white/10 bg-white/[0.06] pl-8 pr-8 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-300/50 focus:outline-none"
                />
                {query ? (
                  <button
                    type="button"
                    aria-label="清空搜索"
                    onClick={() => setQuery('')}
                    className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:text-slate-100"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                ) : null}
                {searchResults.length > 0 ? (
                  <ul className="absolute right-0 top-full z-30 mt-2 w-80 overflow-hidden rounded-xl border border-white/10 bg-[#0a101c]/95 shadow-2xl backdrop-blur-md">
                    {searchResults.map((node) => (
                      <li key={node.id}>
                        <button
                          type="button"
                          onClick={() => handleSearchPick(node)}
                          className="flex w-full items-center justify-between gap-3 px-3 py-2 text-left text-xs text-slate-200 hover:bg-white/10"
                        >
                          <span className="min-w-0">
                            <span className="block truncate font-medium">{node.name}</span>
                            <span className="block truncate text-[10px] text-slate-500">
                              {eraById.get(node.eraId)?.name} · {node.yearLabel}
                            </span>
                          </span>
                          <span
                            className="h-2 w-2 shrink-0 rounded-full"
                            style={{ backgroundColor: domainById.get(node.domainId)?.color }}
                          />
                        </button>
                      </li>
                    ))}
                  </ul>
                ) : null}
              </div>

              <select
                value={eraFilter}
                onChange={(event) => setEraFilter(event.target.value)}
                aria-label="按时代筛选"
                className="h-9 rounded-xl border border-white/10 bg-white/[0.06] px-2 text-xs text-slate-200 focus:border-cyan-300/50 focus:outline-none"
              >
                <option value={ALL}>全部时代</option>
                {state.tree.eras.map((era) => (
                  <option key={era.id} value={era.id}>
                    {era.name}
                  </option>
                ))}
              </select>

              <select
                value={domainFilter}
                onChange={(event) => setDomainFilter(event.target.value)}
                aria-label="按领域筛选"
                className="h-9 rounded-xl border border-white/10 bg-white/[0.06] px-2 text-xs text-slate-200 focus:border-cyan-300/50 focus:outline-none"
              >
                <option value={ALL}>全部领域</option>
                {state.tree.domains.map((domain) => (
                  <option key={domain.id} value={domain.id}>
                    {domain.name}
                  </option>
                ))}
              </select>

              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={() => setAutoRotate((value) => !value)}
                  aria-pressed={autoRotate}
                  title={autoRotate ? '暂停自动旋转' : '开启自动旋转'}
                  className="grid h-9 w-9 place-items-center rounded-xl border border-white/10 bg-white/[0.06] text-slate-300 transition hover:bg-white/10"
                >
                  {autoRotate ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
                </button>
                <button
                  type="button"
                  onClick={() => sceneRef.current?.resetView()}
                  title="重置视角"
                  className="grid h-9 w-9 place-items-center rounded-xl border border-white/10 bg-white/[0.06] text-slate-300 transition hover:bg-white/10"
                >
                  <RotateCcw className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          {/* 操作提示 */}
          <div className="pointer-events-none absolute bottom-3 left-3 z-10 hidden rounded-xl border border-white/10 bg-black/40 px-3 py-2 text-[11px] text-slate-400 backdrop-blur-md sm:left-4 sm:bottom-4 md:block">
            <span className="text-slate-300">左键拖拽</span> 旋转 ·{' '}
            <span className="text-slate-300">右键 / Shift 拖拽</span> 平移 ·{' '}
            <span className="text-slate-300">滚轮</span> 缩放 · <span className="text-slate-300">点击节点</span> 查看详情
          </div>

          {/* 领域图例 */}
          <div className="absolute inset-x-3 bottom-3 z-10 hidden justify-center gap-1.5 overflow-x-auto md:inset-x-4 md:flex">
            {state.tree.domains.map((domain) => {
              const active = domainFilter === ALL || domainFilter === domain.id;
              return (
                <button
                  key={domain.id}
                  type="button"
                  onClick={() => setDomainFilter((current) => (current === domain.id ? ALL : domain.id))}
                  className={`flex shrink-0 items-center gap-2 rounded-full border px-3 py-1.5 text-[11px] backdrop-blur-md transition ${
                    active
                      ? 'border-white/15 bg-black/45 text-slate-200'
                      : 'border-white/5 bg-black/25 text-slate-500'
                  }`}
                >
                  <span
                    className="h-2 w-2 rounded-full"
                    style={{ backgroundColor: domain.color, opacity: active ? 1 : 0.4 }}
                  />
                  {domain.name}
                </button>
              );
            })}
            {eraFilter !== ALL || domainFilter !== ALL || query ? (
              <button
                type="button"
                onClick={resetFilters}
                className="flex shrink-0 items-center gap-1 rounded-full border border-white/15 bg-white/5 px-3 py-1.5 text-[11px] text-slate-200 backdrop-blur-md"
              >
                <X className="h-3 w-3" /> 清除筛选
              </button>
            ) : null}
          </div>

          {/* 节点详情 */}
          {selectedNode ? (
            <aside className="absolute inset-x-0 bottom-0 z-20 flex max-h-[62%] flex-col rounded-t-2xl border-t border-white/10 bg-[#080d17]/95 shadow-2xl backdrop-blur-xl md:inset-y-4 md:left-auto md:right-4 md:max-h-none md:w-[410px] md:rounded-2xl md:border">
              <header className="flex items-start justify-between gap-3 border-b border-white/10 px-5 py-4">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span
                      className="rounded-full px-2 py-0.5 text-[10px]"
                      style={{
                        backgroundColor: `${eraById.get(selectedNode.eraId)?.color ?? '#888'}22`,
                        color: eraById.get(selectedNode.eraId)?.color ?? '#aab',
                      }}
                    >
                      {eraById.get(selectedNode.eraId)?.name}
                    </span>
                    <span
                      className="rounded-full px-2 py-0.5 text-[10px]"
                      style={{
                        backgroundColor: `${domainById.get(selectedNode.domainId)?.color ?? '#888'}22`,
                        color: domainById.get(selectedNode.domainId)?.color ?? '#aab',
                      }}
                    >
                      {domainById.get(selectedNode.domainId)?.name}
                    </span>
                    <span className="text-[10px] text-slate-500">{formatYear(selectedNode.yearValue)}</span>
                  </div>
                  <h2 className="mt-2 truncate font-serif text-xl text-slate-100">{selectedNode.name}</h2>
                  <p className="mt-1 text-[11px] text-slate-400">{selectedNode.yearLabel}</p>
                </div>
                <button
                  type="button"
                  onClick={() => setSelectedId(null)}
                  aria-label="关闭详情"
                  className="rounded-full p-1.5 text-slate-400 transition hover:bg-white/10 hover:text-slate-100"
                >
                  <X className="h-4 w-4" />
                </button>
              </header>

              <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4">
                <p className="text-sm leading-6 text-slate-200">{selectedNode.summary}</p>

                <DetailSection title="为什么必然出现" body={selectedNode.necessity} tone="cyan" />
                <DetailSection title="科学原理" body={selectedNode.principle} tone="violet" />
                <DetailSection title="对文明的影响" body={selectedNode.impact} tone="amber" />

                {selectedNode.materials.length > 0 ? (
                  <section className="mt-5">
                    <h3 className="text-[11px] tracking-[0.2em] text-slate-500">学习资料</h3>
                    <ul className="mt-2 space-y-2">
                      {selectedNode.materials.map((material) => (
                        <li
                          key={`${material.title}-${material.kind}`}
                          className="rounded-xl border border-white/10 bg-white/[0.04] px-3 py-2"
                        >
                          <div className="flex items-start justify-between gap-2">
                            <span className="text-xs font-medium text-slate-200">{material.title}</span>
                            <span className="shrink-0 rounded-full bg-white/10 px-2 py-0.5 text-[10px] text-slate-400">
                              {MATERIAL_KIND_LABEL[material.kind] ?? '资料'}
                            </span>
                          </div>
                          {material.note ? (
                            <p className="mt-1 text-[11px] leading-5 text-slate-500">{material.note}</p>
                          ) : null}
                          {material.url ? (
                            <a
                              href={material.url}
                              target="_blank"
                              rel="noreferrer"
                              className="mt-1 inline-block text-[11px] text-cyan-300 hover:text-cyan-200"
                            >
                              打开链接
                            </a>
                          ) : null}
                        </li>
                      ))}
                    </ul>
                  </section>
                ) : null}

                {selectedNode.tags.length > 0 ? (
                  <div className="mt-4 flex flex-wrap gap-1.5">
                    {selectedNode.tags.map((tag) => (
                      <span
                        key={tag}
                        className="rounded-full border border-white/10 px-2 py-0.5 text-[10px] text-slate-400"
                      >
                        #{tag}
                      </span>
                    ))}
                  </div>
                ) : null}

                {parent || prerequisites.length > 0 || children.length > 0 ? (
                  <section className="mt-5 border-t border-white/10 pt-4">
                    <h3 className="text-[11px] tracking-[0.2em] text-slate-500">技术脉络</h3>
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      {prerequisites.map((node) => (
                        <button
                          key={`pre-${node.id}`}
                          type="button"
                          onClick={() => handleSelect(node.id)}
                          title={`跨学科前置：${domainById.get(node.domainId)?.name ?? ''}`}
                          className="rounded-full border border-teal-300/30 bg-teal-400/10 px-2.5 py-1 text-[11px] text-teal-200 hover:bg-teal-400/20"
                        >
                          ⤴ {node.name}
                        </button>
                      ))}
                      {parent ? (
                        <button
                          type="button"
                          onClick={() => handleSelect(parent.id)}
                          className="rounded-full border border-white/15 bg-white/5 px-2.5 py-1 text-[11px] text-slate-300 hover:bg-white/10"
                        >
                          ← {parent.name}
                        </button>
                      ) : null}
                      {children.map((child) => (
                        <button
                          key={child.id}
                          type="button"
                          onClick={() => handleSelect(child.id)}
                          className="rounded-full border border-white/15 bg-white/5 px-2.5 py-1 text-[11px] text-slate-300 hover:bg-white/10"
                        >
                          {child.name} →
                        </button>
                      ))}
                    </div>
                  </section>
                ) : null}
              </div>

              <footer className="flex items-center justify-between gap-2 border-t border-white/10 px-5 py-3 text-[10px] text-slate-500">
                <span className="flex items-center gap-1">
                  <Compass className="h-3 w-3" aria-hidden />
                  点击空白处取消选中，点击技术脉络可跳转
                </span>
                <span>{visibleIds ? `高亮 ${visibleIds.size} 个节点` : `共 ${state.tree.nodes.length} 个节点`}</span>
              </footer>
            </aside>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function DetailSection({ title, body, tone }: { title: string; body: string; tone: 'cyan' | 'violet' | 'amber' }) {
  if (!body) return null;
  const accent = tone === 'cyan' ? 'text-cyan-300/80' : tone === 'violet' ? 'text-violet-300/80' : 'text-amber-300/80';
  return (
    <section className="mt-5">
      <h3 className={`text-[11px] tracking-[0.2em] ${accent}`}>{title}</h3>
      <p className="mt-1.5 text-[13px] leading-6 text-slate-300">{body}</p>
    </section>
  );
}
