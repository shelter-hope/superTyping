/**
 * 文明树纯函数测试：布局与投影是 3D 场景的地基，出错会导致整棵树的交互失真。
 */
import { describe, expect, it } from 'vitest';

import { createProjector, type CameraState } from './camera';
import { buildLayout, formatYear } from './layout';
import type { CivTree } from '@/services/civ';

const tree: CivTree = {
  eras: [
    { id: 'e1', name: '原始', startYear: -10000, endYear: -3000, summary: '', color: '#111111', sortOrder: 1 },
    { id: 'e2', name: '工业', startYear: 1750, endYear: 1950, summary: '', color: '#222222', sortOrder: 2 },
  ],
  domains: [
    { id: 'd1', name: '能量', description: '', color: '#ff8800', sortOrder: 1 },
    { id: 'd2', name: '信息', description: '', color: '#0088ff', sortOrder: 2 },
  ],
  nodes: [
    {
      id: 'n1', eraId: 'e1', domainId: 'd1', parentId: null, name: '火', yearLabel: '前1万年',
      yearValue: -10000, summary: '', principle: '', necessity: '', impact: '',
      materials: [], tags: [], prerequisiteIds: [], sortOrder: 1,
    },
    {
      id: 'n2', eraId: 'e1', domainId: 'd2', parentId: null, name: '语言', yearLabel: '前1万年',
      yearValue: -9000, summary: '', principle: '', necessity: '', impact: '',
      materials: [], tags: [], prerequisiteIds: [], sortOrder: 2,
    },
    {
      id: 'n3', eraId: 'e2', domainId: 'd1', parentId: 'n1', name: '蒸汽机', yearLabel: '1712',
      yearValue: 1712, summary: '', principle: '', necessity: '', impact: '',
      materials: [], tags: [], prerequisiteIds: ['n2'], sortOrder: 3,
    },
  ],
};

describe('buildLayout', () => {
  it('为每个节点生成位置，并保持时代纵向顺序', () => {
    const layout = buildLayout(tree);
    expect(layout.nodes).toHaveLength(3);
    const n1 = layout.nodeById.get('n1');
    const n3 = layout.nodeById.get('n3');
    expect(n1 && n3).toBeTruthy();
    expect(n1!.pos.y).toBeLessThan(n3!.pos.y);
    expect(layout.eras[0].y).toBeLessThan(layout.eras[1].y);
  });

  it('依赖关系生成跨时代连线，首节点挂到树干', () => {
    const layout = buildLayout(tree);
    expect(layout.edges.some((edge) => edge.fromId === 'n1' && edge.toId === 'n3')).toBe(true);
    expect(layout.edges.some((edge) => edge.kind === 'branch' && edge.toId === 'n2')).toBe(true);
    expect(layout.edges.some((edge) => edge.kind === 'trunk')).toBe(true);
  });

  it('跨学科前置生成独立连线，且不与主依赖重复', () => {
    const layout = buildLayout(tree);
    const prerequisiteEdges = layout.edges.filter((edge) => edge.kind === 'prerequisite');
    expect(prerequisiteEdges).toHaveLength(1);
    expect(prerequisiteEdges[0].fromId).toBe('n2');
    expect(prerequisiteEdges[0].toId).toBe('n3');
    // n1 已是 n3 的 parent，不应重复画前置线
    expect(prerequisiteEdges.some((edge) => edge.fromId === 'n1')).toBe(false);
  });

  it('覆盖跨领域父依赖、同领域兄弟链与未知时代/领域兜底', () => {
    const edgeTree: CivTree = {
      eras: tree.eras,
      domains: tree.domains,
      nodes: [
        node('n1', 'e1', 'd1', null, -10000),
        node('n2', 'e1', 'd2', null, -9000),
        node('n3', 'e2', 'd1', 'n1', 1712, ['n2', 'n2', 'n3', 'missing']),
        node('n4', 'e1', 'd2', null, 5000),
        node('n6', 'e2', 'd1', 'n2', 1800),
        node('n7', 'e9', 'd9', null, 1900),
      ],
    };

    const layout = buildLayout(edgeTree);

    // 重复、自指与不存在的前置均被跳过，只保留 n2 -> n3 一条
    const prerequisites = layout.edges.filter((edge) => edge.kind === 'prerequisite');
    expect(prerequisites).toHaveLength(1);
    expect(prerequisites[0]).toMatchObject({ fromId: 'n2', toId: 'n3' });

    // 父节点跨领域时画 cross 连线
    const cross = layout.edges.find((edge) => edge.toId === 'n6');
    expect(cross?.kind).toBe('cross');
    expect(cross?.fromId).toBe('n2');

    // 无父节点的同领域后继挂到前一个兄弟节点
    const sibling = layout.edges.find((edge) => edge.toId === 'n4');
    expect(sibling?.kind).toBe('chain');
    expect(sibling?.fromId).toBe('n2');

    // 未知时代/领域回退为默认色与 y=0
    const unknown = layout.nodeById.get('n7');
    expect(unknown?.color).toBe('#8fa3c8');
    expect(unknown?.eraColor).toBe('#8fa3c8');
    expect(unknown?.pos.y).toBe(0);
  });
});

function node(
  id: string,
  eraId: string,
  domainId: string,
  parentId: string | null,
  yearValue: number,
  prerequisiteIds: string[] = []
) {
  return {
    id, eraId, domainId, parentId, name: id, yearLabel: '', yearValue,
    summary: '', principle: '', necessity: '', impact: '',
    materials: [], tags: [], prerequisiteIds, sortOrder: 1,
  };
}

describe('camera projection', () => {
  const camera: CameraState = {
    target: { x: 0, y: 0, z: 0 },
    yaw: 0,
    pitch: 0,
    distance: 10,
  };

  it('相机前方的点可投影，背后与过近的点被剔除', () => {
    const projector = createProjector(camera, 800, 600);
    expect(projector.project({ x: 0, y: 0, z: 0 })).not.toBeNull();
    expect(projector.project({ x: 0, y: 0, z: 100 })).toBeNull();
  });

  it('距离越远，屏幕缩放比越小', () => {
    const projector = createProjector(camera, 800, 600);
    // 相机位于 +Z 朝 -Z 观察，因此 z=6 更近、z=-2 更远
    const near = projector.project({ x: 0, y: 0, z: 6 });
    const far = projector.project({ x: 0, y: 0, z: -2 });
    expect(near && far).toBeTruthy();
    expect(near!.scale).toBeGreaterThan(far!.scale);
  });
});

describe('formatYear', () => {
  it('负数显示为公元前', () => {
    expect(formatYear(-400)).toContain('公元前');
    expect(formatYear(2026)).toContain('公元');
  });
});
