/**
 * 文明树 3D 场景：Canvas + 自研透视投影，无第三方 3D 依赖。
 *
 * 交互约定：
 * - 左键拖拽 / 单指滑动：旋转视角
 * - 右键或 Shift + 拖拽 / 双指：平移视角
 * - 滚轮 / 双指捏合：缩放
 * - 点击节点：选中并回调；点击空白：取消选中
 */
import { forwardRef, useEffect, useImperativeHandle, useRef } from 'react';

import {
  CAMERA_LIMITS,
  clamp,
  createProjector,
  focusCamera,
  type CameraState,
  type Vec3,
} from '@/features/civ/camera';
import type { CivLayout, SceneNode } from '@/features/civ/layout';

export interface CivSceneHandle {
  focusNode: (id: string) => void;
  resetView: () => void;
}

interface CivSceneProps {
  layout: CivLayout;
  selectedId: string | null;
  /** null 表示不做筛选，全部高亮 */
  visibleIds: ReadonlySet<string> | null;
  autoRotate: boolean;
  onSelect: (id: string | null) => void;
}

interface ScreenSize {
  width: number;
  height: number;
  dpr: number;
}

interface HitTarget {
  id: string;
  x: number;
  y: number;
  radius: number;
  depth: number;
}

interface Star {
  x: number;
  y: number;
  size: number;
  phase: number;
}

const INITIAL_CAMERA: CameraState = {
  target: { x: 0, y: 0, z: 0 },
  yaw: 0.72,
  pitch: 0.24,
  distance: 28,
};

/** 固定种子生成星空，避免每帧抖动。 */
function createStars(count: number): Star[] {
  const stars: Star[] = [];
  let seed = 20261203;
  const random = () => {
    seed = (seed * 1664525 + 1013904223) % 4294967296;
    return seed / 4294967296;
  };
  for (let i = 0; i < count; i += 1) {
    stars.push({
      x: random(),
      y: random(),
      size: 0.4 + random() * 1.4,
      phase: random() * Math.PI * 2,
    });
  }
  return stars;
}

function hexToRgba(color: string, alpha: number): string {
  const normalized = color.replace('#', '');
  const full = normalized.length === 3
    ? normalized.split('').map((char) => char + char).join('')
    : normalized;
  const value = Number.parseInt(full, 16);
  if (Number.isNaN(value)) return `rgba(150, 170, 210, ${alpha})`;
  const r = (value >> 16) & 255;
  const g = (value >> 8) & 255;
  const b = value & 255;
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

function shortYear(value: number): string {
  const abs = Math.abs(value);
  const text = abs >= 10000
    ? `${(abs / 10000).toFixed(abs >= 100000 ? 0 : 1)}万`
    : `${abs}`;
  return value < 0 ? `前${text}` : text;
}

function lerp(from: number, to: number, t: number): number {
  return from + (to - from) * t;
}

function lerpVec(from: Vec3, to: Vec3, t: number): Vec3 {
  return { x: lerp(from.x, to.x, t), y: lerp(from.y, to.y, t), z: lerp(from.z, to.z, t) };
}

function quadratic(from: Vec3, control: Vec3, to: Vec3, t: number): Vec3 {
  const inv = 1 - t;
  return {
    x: inv * inv * from.x + 2 * inv * t * control.x + t * t * to.x,
    y: inv * inv * from.y + 2 * inv * t * control.y + t * t * to.y,
    z: inv * inv * from.z + 2 * inv * t * control.z + t * t * to.z,
  };
}

export const CivScene = forwardRef<CivSceneHandle, CivSceneProps>(function CivScene(
  { layout, selectedId, visibleIds, autoRotate, onSelect }: CivSceneProps,
  ref,
) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const layoutRef = useRef(layout);
  const cameraRef = useRef<CameraState>({ ...INITIAL_CAMERA, target: { ...INITIAL_CAMERA.target } });
  const desiredRef = useRef<CameraState | null>(null);
  const selectedRef = useRef(selectedId);
  const visibleRef = useRef(visibleIds);
  const autoRotateRef = useRef(autoRotate);
  const onSelectRef = useRef(onSelect);
  const hoverRef = useRef<string | null>(null);
  const hitsRef = useRef<HitTarget[]>([]);
  const starsRef = useRef<Star[]>(createStars(150));
  const sizeRef = useRef<ScreenSize>({ width: 0, height: 0, dpr: 1 });
  const pointersRef = useRef(new Map<number, { x: number; y: number }>());
  const dragRef = useRef<{
    mode: 'orbit' | 'pan';
    lastX: number;
    lastY: number;
    startX: number;
    startY: number;
    moved: number;
    startedAt: number;
  } | null>(null);
  const pinchRef = useRef<{ distance: number; midX: number; midY: number } | null>(null);

  useEffect(() => {
    layoutRef.current = layout;
  }, [layout]);

  useEffect(() => {
    selectedRef.current = selectedId;
  }, [selectedId]);

  useEffect(() => {
    visibleRef.current = visibleIds;
  }, [visibleIds]);

  useEffect(() => {
    autoRotateRef.current = autoRotate;
  }, [autoRotate]);

  useEffect(() => {
    onSelectRef.current = onSelect;
  }, [onSelect]);

  useImperativeHandle(ref, () => ({
    focusNode(id: string) {
      const node = layoutRef.current.nodeById.get(id);
      if (!node) return;
      desiredRef.current = focusCamera(cameraRef.current, node.pos);
    },
    resetView() {
      desiredRef.current = { ...INITIAL_CAMERA, target: { ...INITIAL_CAMERA.target } };
    },
  }), []);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    const context = canvas.getContext('2d');
    if (!context) return undefined;

    const resize = () => {
      const rect = canvas.getBoundingClientRect();
      const dpr = Math.min(2, window.devicePixelRatio || 1);
      canvas.width = Math.max(1, Math.round(rect.width * dpr));
      canvas.height = Math.max(1, Math.round(rect.height * dpr));
      sizeRef.current = { width: rect.width, height: rect.height, dpr };
    };

    resize();
    const observer = new ResizeObserver(resize);
    observer.observe(canvas);

    const handleWheel = (event: WheelEvent) => {
      event.preventDefault();
      const camera = cameraRef.current;
      camera.distance = clamp(
        camera.distance * Math.exp(event.deltaY * 0.0012),
        CAMERA_LIMITS.minDistance,
        CAMERA_LIMITS.maxDistance,
      );
      desiredRef.current = null;
    };
    canvas.addEventListener('wheel', handleWheel, { passive: false });

    let frame = 0;

    const animateCamera = () => {
      const desired = desiredRef.current;
      if (!desired) return;
      const camera = cameraRef.current;
      camera.target = lerpVec(camera.target, desired.target, 0.12);
      camera.yaw = lerp(camera.yaw, desired.yaw, 0.12);
      camera.pitch = lerp(camera.pitch, desired.pitch, 0.12);
      camera.distance = lerp(camera.distance, desired.distance, 0.12);
      const settled = Math.hypot(
        camera.target.x - desired.target.x,
        camera.target.y - desired.target.y,
        camera.target.z - desired.target.z,
      ) < 0.01
        && Math.abs(camera.yaw - desired.yaw) < 0.004
        && Math.abs(camera.pitch - desired.pitch) < 0.004
        && Math.abs(camera.distance - desired.distance) < 0.03;
      if (settled) {
        camera.target = { ...desired.target };
        camera.yaw = desired.yaw;
        camera.pitch = desired.pitch;
        camera.distance = desired.distance;
        desiredRef.current = null;
      }
    };

    const draw = (now: number) => {
      const { width, height, dpr } = sizeRef.current;
      if (width === 0 || height === 0) return;
      context.setTransform(dpr, 0, 0, dpr, 0, 0);

      const background = context.createRadialGradient(
        width * 0.5, height * 0.3, 0,
        width * 0.5, height * 0.5, Math.max(width, height) * 0.8,
      );
      background.addColorStop(0, '#0c1626');
      background.addColorStop(0.55, '#070b14');
      background.addColorStop(1, '#03050a');
      context.fillStyle = background;
      context.fillRect(0, 0, width, height);

      // 星空
      for (const star of starsRef.current) {
        const alpha = 0.18 + 0.22 * (0.5 + 0.5 * Math.sin(now / 1600 + star.phase));
        context.fillStyle = `rgba(190, 214, 255, ${alpha})`;
        context.beginPath();
        context.arc(star.x * width, star.y * height, star.size, 0, Math.PI * 2);
        context.fill();
      }

      const projector = createProjector(cameraRef.current, width, height);
      const scene = layoutRef.current;
      const selected = selectedRef.current;
      const visible = visibleRef.current;
      const hovered = hoverRef.current;

      const isDimmed = (id?: string | null) => Boolean(visible && id && !visible.has(id));

      // 时代环：横向时间层，帮助建立深度感
      for (const era of scene.eras) {
        const samples = 84;
        context.beginPath();
        let started = false;
        for (let i = 0; i <= samples; i += 1) {
          const angle = (i / samples) * Math.PI * 2;
          const point = projector.project({
            x: Math.cos(angle) * scene.ringRadius,
            y: era.y,
            z: Math.sin(angle) * scene.ringRadius,
          });
          if (!point) {
            started = false;
            continue;
          }
          if (!started) {
            context.moveTo(point.x, point.y);
            started = true;
          } else {
            context.lineTo(point.x, point.y);
          }
        }
        context.strokeStyle = hexToRgba(era.color, 0.16);
        context.lineWidth = 1;
        context.stroke();

        const label = projector.project({
          x: Math.cos(-0.85) * (scene.ringRadius + 0.5),
          y: era.y,
          z: Math.sin(-0.85) * (scene.ringRadius + 0.5),
        });
        if (label) {
          context.textAlign = 'left';
          context.textBaseline = 'middle';
          context.font = '600 11px "Noto Serif SC", "Inter", serif';
          context.fillStyle = hexToRgba(era.color, 0.92);
          context.fillText(era.name, label.x, label.y - 7);
          context.font = '10px "JetBrains Mono", monospace';
          context.fillStyle = 'rgba(170, 186, 210, 0.72)';
          context.fillText(`${shortYear(era.startYear)} — ${shortYear(era.endYear)}`, label.x, label.y + 7);
        }
      }

      // 树干
      const bottom = scene.eras.length > 0 ? scene.eras[0].y - 0.6 : -1;
      const top = scene.eras.length > 0 ? scene.eras[scene.eras.length - 1].y + 0.6 : 1;
      const trunkFrom = projector.project({ x: 0, y: bottom, z: 0 });
      const trunkTo = projector.project({ x: 0, y: top, z: 0 });
      if (trunkFrom && trunkTo) {
        context.save();
        context.strokeStyle = 'rgba(196, 214, 255, 0.42)';
        context.lineWidth = 2;
        context.shadowColor = 'rgba(120, 170, 255, 0.8)';
        context.shadowBlur = 16;
        context.beginPath();
        context.moveTo(trunkFrom.x, trunkFrom.y);
        context.lineTo(trunkTo.x, trunkTo.y);
        context.stroke();
        context.restore();
      }

      // 树枝连线
      for (const edge of scene.edges) {
        const focused = Boolean(selected && (edge.fromId === selected || edge.toId === selected));
        const dimmed = (edge.fromId && isDimmed(edge.fromId) && edge.fromId !== selected)
          || (edge.toId && isDimmed(edge.toId) && edge.toId !== selected);
        const alphaBase = edge.kind === 'cross' ? 0.3
          : edge.kind === 'prerequisite' ? 0.2
            : edge.kind === 'trunk' ? 0.5 : 0.44;
        const alpha = alphaBase * (focused ? 1.9 : dimmed ? 0.3 : 1);
        context.save();
        context.strokeStyle = hexToRgba(edge.color, Math.min(1, alpha));
        context.lineWidth = focused ? 2.1 : edge.kind === 'cross' ? 0.9 : edge.kind === 'prerequisite' ? 0.7 : 1.2;
        if (edge.kind === 'cross') context.setLineDash([4, 5]);
        if (edge.kind === 'prerequisite') context.setLineDash([2, 7]);
        if (focused) {
          context.shadowColor = hexToRgba(edge.color, 0.9);
          context.shadowBlur = 10;
        }
        context.beginPath();
        let started = false;
        const segments = 22;
        for (let i = 0; i <= segments; i += 1) {
          const point = projector.project(quadratic(edge.from, edge.control, edge.to, i / segments));
          if (!point) {
            started = false;
            continue;
          }
          if (!started) {
            context.moveTo(point.x, point.y);
            started = true;
          } else {
            context.lineTo(point.x, point.y);
          }
        }
        context.stroke();
        context.restore();
      }

      // 节点：按深度排序，远的先画
      const projected = scene.nodes
        .map((node) => {
          const point = projector.project(node.pos);
          return point ? { node, point } : null;
        })
        .filter((item): item is { node: SceneNode; point: NonNullable<ReturnType<typeof projector.project>> } => Boolean(item))
        .sort((a, b) => b.point.depth - a.point.depth);

      const hits: HitTarget[] = [];

      for (const { node, point } of projected) {
        if (point.x < -80 || point.x > width + 80 || point.y < -80 || point.y > height + 80) continue;
        const dimmed = Boolean(visible && !visible.has(node.id));
        const isSelected = node.id === selected;
        const isHovered = node.id === hovered;
        const radius = clamp(node.radius * point.scale, 2.4, 20);
        const alpha = dimmed ? 0.14 : 1;

        hits.push({
          id: node.id,
          x: point.x,
          y: point.y,
          radius: Math.max(radius, 9),
          depth: point.depth,
        });

        if (isSelected) {
          const pulse = 1 + Math.sin(now / 260) * 0.08;
          context.save();
          context.strokeStyle = 'rgba(255, 255, 255, 0.9)';
          context.lineWidth = 1.8;
          context.shadowColor = hexToRgba(node.color, 0.95);
          context.shadowBlur = 18;
          context.beginPath();
          context.arc(point.x, point.y, (radius + 6) * pulse, 0, Math.PI * 2);
          context.stroke();
          context.restore();
        } else if (isHovered) {
          context.strokeStyle = 'rgba(255, 255, 255, 0.55)';
          context.lineWidth = 1.2;
          context.beginPath();
          context.arc(point.x, point.y, radius + 4, 0, Math.PI * 2);
          context.stroke();
        }

        const gradient = context.createRadialGradient(
          point.x - radius * 0.32,
          point.y - radius * 0.32,
          radius * 0.15,
          point.x,
          point.y,
          radius,
        );
        gradient.addColorStop(0, `rgba(255, 255, 255, ${0.92 * alpha})`);
        gradient.addColorStop(0.4, hexToRgba(node.color, 0.95 * alpha));
        gradient.addColorStop(1, hexToRgba(node.color, 0.08 * alpha));
        context.fillStyle = gradient;
        context.beginPath();
        context.arc(point.x, point.y, radius, 0, Math.PI * 2);
        context.fill();

        const showLabel = !dimmed && (radius > 4.4 || isSelected || isHovered);
        if (showLabel) {
          const fontSize = clamp(radius * 0.86, 9, 13);
          context.textAlign = 'center';
          context.textBaseline = 'top';
          context.font = `${isSelected ? 600 : 500} ${fontSize}px "Noto Serif SC", "Inter", serif`;
          context.fillStyle = isSelected ? 'rgba(255, 255, 255, 0.98)' : 'rgba(220, 230, 245, 0.86)';
          context.shadowColor = 'rgba(0, 0, 0, 0.85)';
          context.shadowBlur = 5;
          context.fillText(node.data.name, point.x, point.y + radius + 4);
          context.shadowBlur = 0;
        }
      }

      hitsRef.current = hits;
    };

    const loop = (now: number) => {
      animateCamera();
      if (autoRotateRef.current && !dragRef.current && pointersRef.current.size === 0) {
        cameraRef.current.yaw += 0.002;
      }
      draw(now);
      frame = requestAnimationFrame(loop);
    };
    frame = requestAnimationFrame(loop);

    return () => {
      cancelAnimationFrame(frame);
      observer.disconnect();
      canvas.removeEventListener('wheel', handleWheel);
    };
  }, []);

  const toLocal = (event: React.PointerEvent<HTMLCanvasElement>) => {
    const rect = event.currentTarget.getBoundingClientRect();
    return { x: event.clientX - rect.left, y: event.clientY - rect.top };
  };

  const pickNode = (x: number, y: number): HitTarget | null => {
    let best: HitTarget | null = null;
    for (const hit of hitsRef.current) {
      const distance = Math.hypot(hit.x - x, hit.y - y);
      if (distance > hit.radius + 4) continue;
      if (!best || hit.depth < best.depth) best = hit;
    }
    return best;
  };

  const handlePointerDown = (event: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = event.currentTarget;
    canvas.setPointerCapture(event.pointerId);
    const point = toLocal(event);
    pointersRef.current.set(event.pointerId, point);

    if (pointersRef.current.size >= 2) {
      const [first, second] = [...pointersRef.current.values()];
      pinchRef.current = {
        distance: Math.max(1, Math.hypot(first.x - second.x, first.y - second.y)),
        midX: (first.x + second.x) / 2,
        midY: (first.y + second.y) / 2,
      };
      dragRef.current = null;
      return;
    }

    const mode: 'orbit' | 'pan' = event.button === 2 || event.shiftKey ? 'pan' : 'orbit';
    dragRef.current = {
      mode,
      lastX: point.x,
      lastY: point.y,
      startX: point.x,
      startY: point.y,
      moved: 0,
      startedAt: performance.now(),
    };
    canvas.style.cursor = 'grabbing';
  };

  const handlePointerMove = (event: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = event.currentTarget;
    const point = toLocal(event);

    if (pointersRef.current.has(event.pointerId)) {
      pointersRef.current.set(event.pointerId, point);
    }

    // 双指：捏合缩放 + 中点平移
    if (pointersRef.current.size >= 2 && pinchRef.current) {
      const [first, second] = [...pointersRef.current.values()];
      const distance = Math.max(1, Math.hypot(first.x - second.x, first.y - second.y));
      const midX = (first.x + second.x) / 2;
      const midY = (first.y + second.y) / 2;
      const previous = pinchRef.current;
      const camera = cameraRef.current;
      camera.distance = clamp(
        camera.distance * (previous.distance / distance),
        CAMERA_LIMITS.minDistance,
        CAMERA_LIMITS.maxDistance,
      );
      const { width, height } = sizeRef.current;
      const projector = createProjector(camera, width, height);
      const dx = midX - previous.midX;
      const dy = midY - previous.midY;
      const factor = camera.distance * 0.0018;
      camera.target = {
        x: camera.target.x + (-projector.right.x * dx + projector.up.x * dy) * factor,
        y: camera.target.y + (-projector.right.y * dx + projector.up.y * dy) * factor,
        z: camera.target.z + (-projector.right.z * dx + projector.up.z * dy) * factor,
      };
      pinchRef.current = { distance, midX, midY };
      desiredRef.current = null;
      return;
    }

    const drag = dragRef.current;
    if (!drag) {
      const hit = pickNode(point.x, point.y);
      hoverRef.current = hit?.id ?? null;
      canvas.style.cursor = hit ? 'pointer' : 'grab';
      return;
    }

    const dx = point.x - drag.lastX;
    const dy = point.y - drag.lastY;
    drag.lastX = point.x;
    drag.lastY = point.y;
    drag.moved += Math.abs(dx) + Math.abs(dy);

    const camera = cameraRef.current;
    if (drag.mode === 'orbit') {
      camera.yaw -= dx * 0.005;
      camera.pitch = clamp(camera.pitch + dy * 0.005, CAMERA_LIMITS.minPitch, CAMERA_LIMITS.maxPitch);
    } else {
      const { width, height } = sizeRef.current;
      const projector = createProjector(camera, width, height);
      const factor = camera.distance * 0.0016;
      camera.target = {
        x: camera.target.x + (-projector.right.x * dx + projector.up.x * dy) * factor,
        y: camera.target.y + (-projector.right.y * dx + projector.up.y * dy) * factor,
        z: camera.target.z + (-projector.right.z * dx + projector.up.z * dy) * factor,
      };
    }
    desiredRef.current = null;
  };

  const handlePointerUp = (event: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = event.currentTarget;
    const point = toLocal(event);
    const drag = dragRef.current;
    const wasSingle = pointersRef.current.size === 1;

    if (drag && wasSingle) {
      const elapsed = performance.now() - drag.startedAt;
      if (drag.moved < 6 && elapsed < 600) {
        const hit = pickNode(point.x, point.y);
        onSelectRef.current(hit?.id ?? null);
      }
    }

    pointersRef.current.delete(event.pointerId);
    if (pointersRef.current.size < 2) pinchRef.current = null;
    if (pointersRef.current.size === 0) {
      dragRef.current = null;
      canvas.style.cursor = 'grab';
    }
  };

  return (
    <canvas
      ref={canvasRef}
      role="img"
      aria-label="文明树三维时间轴：可拖拽旋转、滚轮缩放、右键平移，点击节点查看详情"
      className="h-full w-full touch-none select-none"
      style={{ cursor: 'grab' }}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerUp}
      onContextMenu={(event) => event.preventDefault()}
    />
  );
});
