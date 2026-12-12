import path from 'node:path';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    environment: 'node',
    include: ['src/**/*.test.{ts,tsx}', 'src/**/*.spec.{ts,tsx}'],
    globals: false,
    // 覆盖率门禁与后端 JaCoCo 对齐：阈值是渐进基线，只允许上调（见 docs/architecture/product-maturity-and-roadmap.md 工程效能项）。
    // 逻辑层（features/workbench/game/db/services/utils/hooks/contexts/lib）统一统计；hooks/contexts 与 features 内组件
    // 通过逐文件 `@vitest-environment jsdom` + Testing Library 做渲染级验证。pages/components/ui 仍需浏览器级验证，暂不纳入。
    coverage: {
      provider: 'v8',
      reporter: ['text', 'json-summary'],
      include: ['src/**/*.{ts,tsx}'],
      exclude: [
        'src/**/*.test.{ts,tsx}',
        'src/**/*.spec.{ts,tsx}',
        'src/components/**',
        'src/pages/**',
        'src/types/**',
        'src/App.tsx',
        'src/main.tsx',
        'src/routes.tsx',
        'src/workbench/apps/**',
        'src/vite-env.d.ts',
        'src/**/*.d.ts',
      ],
      thresholds: {
        // 2026-12-12 继续补齐工作台事件总线/应用生命周期/远程清单注册/首页内容契约/toast 订阅后实测 98.12% 行 / 97.42% 函数，保留约 5 点行覆盖缓冲。
        lines: 93,
        statements: 93,
        functions: 92,
      },
    },
  },
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
});
