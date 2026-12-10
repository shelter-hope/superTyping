/**
 * 文明树 3D 相机：右手坐标系下的轨道相机与透视投影。
 * 无第三方依赖，供 Canvas 渲染器共用；所有函数无副作用（renderer 只读返回值）。
 */

export interface Vec3 {
  x: number;
  y: number;
  z: number;
}

export interface CameraState {
  /** 轨道中心（世界坐标） */
  target: Vec3;
  /** 水平旋转角（弧度） */
  yaw: number;
  /** 俯仰角（弧度），正值从上方俯视 */
  pitch: number;
  distance: number;
}

export interface ProjectedPoint {
  x: number;
  y: number;
  /** 世界单位到屏幕像素的缩放比（用于节点半径与字号） */
  scale: number;
  /** 相机前向深度，越大越远 */
  depth: number;
}

export interface Projector {
  position: Vec3;
  right: Vec3;
  up: Vec3;
  project: (point: Vec3) => ProjectedPoint | null;
}

export const CAMERA_LIMITS = {
  minDistance: 5,
  maxDistance: 60,
  minPitch: -1.32,
  maxPitch: 1.32,
};

const FOV_DEG = 46;
const NEAR = 0.15;

export function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

export function vec(x: number, y: number, z: number): Vec3 {
  return { x, y, z };
}

export function add(a: Vec3, b: Vec3): Vec3 {
  return { x: a.x + b.x, y: a.y + b.y, z: a.z + b.z };
}

export function sub(a: Vec3, b: Vec3): Vec3 {
  return { x: a.x - b.x, y: a.y - b.y, z: a.z - b.z };
}

export function scale(a: Vec3, factor: number): Vec3 {
  return { x: a.x * factor, y: a.y * factor, z: a.z * factor };
}

export function dot(a: Vec3, b: Vec3): number {
  return a.x * b.x + a.y * b.y + a.z * b.z;
}

export function cross(a: Vec3, b: Vec3): Vec3 {
  return {
    x: a.y * b.z - a.z * b.y,
    y: a.z * b.x - a.x * b.z,
    z: a.x * b.y - a.y * b.x,
  };
}

export function normalize(a: Vec3): Vec3 {
  const length = Math.hypot(a.x, a.y, a.z) || 1;
  return { x: a.x / length, y: a.y / length, z: a.z / length };
}

/** 根据轨道参数求相机世界坐标（球坐标）。 */
export function cameraPosition(camera: CameraState): Vec3 {
  const cosPitch = Math.cos(camera.pitch);
  return {
    x: camera.target.x + camera.distance * cosPitch * Math.sin(camera.yaw),
    y: camera.target.y + camera.distance * Math.sin(camera.pitch),
    z: camera.target.z + camera.distance * cosPitch * Math.cos(camera.yaw),
  };
}

/**
 * 构建透视投影器：返回 project(world) -> 屏幕坐标。
 * 视口使用 CSS 像素，调用方负责 devicePixelRatio 缩放。
 */
export function createProjector(camera: CameraState, width: number, height: number): Projector {
  const position = cameraPosition(camera);
  const forward = normalize(sub(camera.target, position));
  const worldUp = vec(0, 1, 0);
  // 视线与世界上方向接近平行时叉积退化，改用 Z 轴兜底
  const rightward = normalize(cross(forward, worldUp));
  const right = Math.hypot(rightward.x, rightward.y, rightward.z) < 1e-4
    ? vec(1, 0, 0)
    : rightward;
  const up = normalize(cross(right, forward));
  const focal = height / 2 / Math.tan((FOV_DEG * Math.PI) / 360);
  const centerX = width / 2;
  const centerY = height / 2;

  return {
    position,
    right,
    up,
    project(point: Vec3): ProjectedPoint | null {
      const rel = sub(point, position);
      const depth = dot(rel, forward);
      if (depth <= NEAR) return null;
      const scale = focal / depth;
      return {
        x: centerX + dot(rel, right) * scale,
        y: centerY - dot(rel, up) * scale,
        scale,
        depth,
      };
    },
  };
}

/** 选中节点时的相机目标：看向节点并适度拉近。 */
export function focusCamera(camera: CameraState, point: Vec3): CameraState {
  return {
    target: point,
    yaw: camera.yaw,
    pitch: clamp(camera.pitch + 0.08, CAMERA_LIMITS.minPitch, CAMERA_LIMITS.maxPitch),
    distance: clamp(camera.distance * 0.55, 6.5, CAMERA_LIMITS.maxDistance),
  };
}
