import type { WorkbenchAppManifest } from './types';

/**
 * 远程应用本地开发覆盖清单（Phase 4-A）：仅在 dev 构建参与合并（同 id 覆盖、其余追加），
 * 用于在后端清单未就绪时本地联调 RemoteAppHost。生产构建恒为空表。
 * 示例（取消注释并替换为实际部署地址即可）：
 * const demoFixture: WorkbenchAppManifest = {
 *   id: 'demo-remote', title: '远程演示', blurb: '本地 RemoteAppHost 联调夹具',
 *   icon: 'sparkles', order: 80, enabled: true,
 *   basePath: '/demo-remote', homePath: '/demo-remote', routes: [],
 *   category: 'tool',
 *   remote: { entryUrl: 'http://localhost:3100', allowedOrigins: ['http://localhost:3100'], sandbox: 'iframe' },
 * };
 */
export const localRemoteApps: WorkbenchAppManifest[] = [];
