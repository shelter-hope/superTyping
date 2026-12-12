/**
 * 文明树相机纯函数测试：投影退化路径与缩放边界决定 3D 场景是否可交互。
 */
import { describe, expect, it } from 'vitest';

import {
  CAMERA_LIMITS,
  add,
  cameraPosition,
  clamp,
  createProjector,
  cross,
  dot,
  focusCamera,
  normalize,
  scale,
  sub,
  vec,
  type CameraState,
} from './camera';

const camera: CameraState = { target: vec(0, 0, 0), yaw: 0, pitch: 0, distance: 20 };

describe('civ camera 向量工具', () => {
  it('提供基础向量运算与区间裁剪', () => {
    expect(clamp(12, 0, 10)).toBe(10);
    expect(clamp(-3, 0, 10)).toBe(0);
    expect(add(vec(1, 2, 3), vec(4, 5, 6))).toEqual({ x: 5, y: 7, z: 9 });
    expect(sub(vec(4, 5, 6), vec(1, 2, 3))).toEqual({ x: 3, y: 3, z: 3 });
    expect(scale(vec(1, 2, 3), 2)).toEqual({ x: 2, y: 4, z: 6 });
    expect(dot(vec(1, 2, 3), vec(4, 5, 6))).toBe(32);
    expect(cross(vec(1, 0, 0), vec(0, 1, 0))).toEqual({ x: 0, y: 0, z: 1 });
    expect(normalize(vec(0, 0, 0))).toEqual({ x: 0, y: 0, z: 0 });
  });
});

describe('civ camera 投影', () => {
  it('按球坐标求相机位置', () => {
    const position = cameraPosition({ ...camera, yaw: Math.PI / 2 });

    expect(position.x).toBeCloseTo(20);
    expect(position.y).toBeCloseTo(0);
    expect(position.z).toBeCloseTo(0);
  });

  it('相机前方的点可投影，落在近裁剪面后的点返回 null', () => {
    const projector = createProjector(camera, 800, 600);

    const front = projector.project(vec(0, 0, 0));
    expect(front).not.toBeNull();
    expect(front?.depth).toBeCloseTo(20);
    expect(projector.project(vec(0, 0, 20))).toBeNull();
  });

  it('正视俯仰导致叉积退化时使用 X 轴作为右向量', () => {
    const projector = createProjector({ ...camera, pitch: Math.PI / 2 }, 800, 600);

    expect(projector.right.x).toBeCloseTo(1);
    expect(projector.right.y).toBeCloseTo(0);
    expect(projector.right.z).toBeCloseTo(0);
  });
});

describe('civ camera 聚焦', () => {
  it('聚焦节点时拉近距离并裁剪俯仰与距离', () => {
    const focused = focusCamera(
      { ...camera, pitch: CAMERA_LIMITS.maxPitch, distance: 200 },
      vec(5, 6, 7)
    );

    expect(focused.target).toEqual(vec(5, 6, 7));
    expect(focused.pitch).toBe(CAMERA_LIMITS.maxPitch);
    expect(focused.distance).toBe(CAMERA_LIMITS.maxDistance);

    const nearby = focusCamera({ ...camera, distance: 1 }, vec(0, 0, 0));
    expect(nearby.distance).toBe(6.5);
  });
});
