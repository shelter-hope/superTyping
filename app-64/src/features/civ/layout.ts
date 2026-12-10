/**
 * 文明树布局：把后端的时间轴数据映射为 3D 场景。
 *
 * 设计意图：
 * - 纵向（Y）严格按时代顺序，一棵「时间之树」自下而上生长；
 * - 横向按技术领域分叉，同一领域的节点随时代向外螺旋展开；
 * - 主依赖（parentId）构成树的主干与分支，跨领域时画虚线；
 * - 前置关系（prerequisiteIds）是额外的多对多连线，用于呈现学科复合与基础学科支撑。
 * 布局是纯函数，前端筛选与检索只改变可见性，不影响节点位置。
 */
import type { CivDomain, CivNode, CivTree } from '@/services/civ';

import { vec, type Vec3 } from './camera';

export type SceneEdgeKind = 'trunk' | 'branch' | 'chain' | 'cross' | 'prerequisite';

export interface SceneNode {
  id: string;
  data: CivNode;
  pos: Vec3;
  /** 世界单位半径，屏幕半径由投影缩放比换算 */
  radius: number;
  color: string;
  eraColor: string;
  /** 同领域内的顺序，用于依赖连线与聚焦 */
  chainIndex: number;
}

export interface SceneEdge {
  id: string;
  from: Vec3;
  to: Vec3;
  control: Vec3;
  color: string;
  kind: SceneEdgeKind;
  fromId?: string;
  toId?: string;
}

export interface SceneEra {
  id: string;
  name: string;
  startYear: number;
  endYear: number;
  summary: string;
  color: string;
  y: number;
}

export interface CivLayout {
  nodes: SceneNode[];
  edges: SceneEdge[];
  eras: SceneEra[];
  domains: CivDomain[];
  nodeById: Map<string, SceneNode>;
  /** 时代环半径 */
  ringRadius: number;
  center: Vec3;
}

const ERA_GAP = 2.5;
const BRANCH_BASE_RADIUS = 2.9;
const BRANCH_ERA_STEP = 0.58;
const MAX_RING_RADIUS = 9.6;

export function buildLayout(tree: CivTree): CivLayout {
  const eras = [...tree.eras].sort((a, b) => a.sortOrder - b.sortOrder);
  const domains = [...tree.domains].sort((a, b) => a.sortOrder - b.sortOrder);
  const eraIndex = new Map<string, number>();
  const eraY = new Map<string, number>();
  const eraColor = new Map<string, string>();
  const offset = ((eras.length - 1) * ERA_GAP) / 2;

  eras.forEach((era, index) => {
    eraIndex.set(era.id, index);
    eraY.set(era.id, index * ERA_GAP - offset);
    eraColor.set(era.id, era.color);
  });

  const domainIndex = new Map<string, number>();
  const domainColor = new Map<string, string>();
  domains.forEach((domain, index) => {
    domainIndex.set(domain.id, index);
    domainColor.set(domain.id, domain.color);
  });

  const sceneNodes: SceneNode[] = [];
  const nodeById = new Map<string, SceneNode>();
  const nodesByDomain = new Map<string, CivNode[]>();

  for (const node of tree.nodes) {
    const list = nodesByDomain.get(node.domainId) ?? [];
    list.push(node);
    nodesByDomain.set(node.domainId, list);
  }

  nodesByDomain.forEach((list, domainId) => {
    list.sort((a, b) => a.yearValue - b.yearValue || a.sortOrder - b.sortOrder);
    const byEra = new Map<string, CivNode[]>();
    for (const node of list) {
      const group = byEra.get(node.eraId) ?? [];
      group.push(node);
      byEra.set(node.eraId, group);
    }

    byEra.forEach((group, eraId) => {
      const index = eraIndex.get(eraId) ?? 0;
      const baseY = eraY.get(eraId) ?? 0;
      const domainAngle = ((domainIndex.get(domainId) ?? 0) / Math.max(1, domains.length)) * Math.PI * 2;
      group.forEach((node, groupIndex) => {
        const spread = groupIndex - (group.length - 1) / 2;
        const radius = Math.min(
          MAX_RING_RADIUS - 0.5,
          BRANCH_BASE_RADIUS + index * BRANCH_ERA_STEP + spread * 0.34,
        );
        const angle = domainAngle + index * 0.1 + spread * 0.15;
        const sceneNode: SceneNode = {
          id: node.id,
          data: node,
          pos: vec(Math.cos(angle) * radius, baseY + spread * 0.38, Math.sin(angle) * radius),
          radius: 0.15 + Math.min(0.1, list.length * 0.001),
          color: domainColor.get(domainId) ?? '#8fa3c8',
          eraColor: eraColor.get(eraId) ?? '#8fa3c8',
          chainIndex: list.findIndex((item) => item.id === node.id),
        };
        sceneNodes.push(sceneNode);
        nodeById.set(node.id, sceneNode);
      });
    });
  });

  const edges: SceneEdge[] = [];
  // 树干：时代中心之间的垂直连线
  for (let i = 1; i < eras.length; i += 1) {
    const fromY = eraY.get(eras[i - 1].id) ?? 0;
    const toY = eraY.get(eras[i].id) ?? 0;
    edges.push({
      id: `trunk-${i}`,
      from: vec(0, fromY, 0),
      to: vec(0, toY, 0),
      control: vec(0, (fromY + toY) / 2, 0),
      color: eras[i].color,
      kind: 'trunk',
    });
  }

  for (const node of sceneNodes) {
    // 前置关系先画：与主依赖重复时不重复连线，避免视觉噪声
    const linked = new Set<string>();
    for (const prerequisiteId of node.data.prerequisiteIds ?? []) {
      if (prerequisiteId === node.id || prerequisiteId === node.data.parentId || linked.has(prerequisiteId)) {
        continue;
      }
      const source = nodeById.get(prerequisiteId);
      if (!source) continue;
      linked.add(prerequisiteId);
      edges.push({
        id: `pre-${source.id}->${node.id}`,
        from: source.pos,
        to: node.pos,
        control: curveControl(source.pos, node.pos),
        color: source.color,
        kind: 'prerequisite',
        fromId: source.id,
        toId: node.id,
      });
    }

    const parent = node.data.parentId ? nodeById.get(node.data.parentId) : undefined;
    if (parent) {
      edges.push({
        id: `${parent.id}->${node.id}`,
        from: parent.pos,
        to: node.pos,
        control: curveControl(parent.pos, node.pos),
        color: parent.data.domainId === node.data.domainId ? node.color : parent.color,
        kind: parent.data.domainId === node.data.domainId ? 'chain' : 'cross',
        fromId: parent.id,
        toId: node.id,
      });
      continue;
    }

    const siblings = nodesByDomain.get(node.data.domainId) ?? [];
    const sorted = [...siblings].sort((a, b) => a.yearValue - b.yearValue || a.sortOrder - b.sortOrder);
    const position = sorted.findIndex((item) => item.id === node.id);
    const previous = position > 0 ? nodeById.get(sorted[position - 1].id) : undefined;
    if (previous) {
      edges.push({
        id: `${previous.id}->${node.id}`,
        from: previous.pos,
        to: node.pos,
        control: curveControl(previous.pos, node.pos),
        color: node.color,
        kind: 'chain',
        fromId: previous.id,
        toId: node.id,
      });
    } else {
      const anchor = vec(0, node.pos.y, 0);
      edges.push({
        id: `root->${node.id}`,
        from: anchor,
        to: node.pos,
        control: curveControl(anchor, node.pos),
        color: node.color,
        kind: 'branch',
        toId: node.id,
      });
    }
  }

  return {
    nodes: sceneNodes,
    edges,
    eras: eras.map((era) => ({
      id: era.id,
      name: era.name,
      startYear: era.startYear,
      endYear: era.endYear,
      summary: era.summary,
      color: era.color,
      y: eraY.get(era.id) ?? 0,
    })),
    domains,
    nodeById,
    ringRadius: MAX_RING_RADIUS,
    center: vec(0, 0, 0),
  };
}

/** 控制点把曲线向外推，形成树枝而非直线。 */
function curveControl(from: Vec3, to: Vec3): Vec3 {
  const mid = {
    x: (from.x + to.x) / 2,
    y: (from.y + to.y) / 2,
    z: (from.z + to.z) / 2,
  };
  const outward = Math.hypot(mid.x, mid.z) || 1;
  return {
    x: mid.x + (mid.x / outward) * 0.55,
    y: mid.y + 0.25,
    z: mid.z + (mid.z / outward) * 0.55,
  };
}

/** 可读年份：负数显示为「公元前」。 */
export function formatYear(value: number): string {
  if (value < 0) {
    return `公元前 ${Math.abs(value)} 年`;
  }
  return `公元 ${value} 年`;
}
