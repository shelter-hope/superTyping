// @vitest-environment jsdom
/**
 * LegacyRedirect 测试：旧路径参数替换、query/hash 保留与 replace 跳转语义。
 */
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';

import LegacyRedirect from './LegacyRedirect';

function LocationProbe() {
  const location = useLocation();
  return <div data-testid="location">{`${location.pathname}${location.search}${location.hash}`}</div>;
}

function renderLegacy(path: string, to: string, pattern = '/legacy' as string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path={pattern} element={<LegacyRedirect to={to} />} />
        <Route path="*" element={null} />
      </Routes>
      <LocationProbe />
    </MemoryRouter>
  );
}

afterEach(cleanup);

describe('workbench LegacyRedirect', () => {
  it('保留 query 与 hash 并替换到新路径', () => {
    renderLegacy('/legacy?tab=a#frag', '/apps/target');

    expect(screen.getByTestId('location').textContent).toBe('/apps/target?tab=a#frag');
  });

  it('按 path 参数替换占位并做 URI 编码', () => {
    renderLegacy('/legacy/a%20b', '/apps/item/:id', '/legacy/:id');

    expect(screen.getByTestId('location').textContent).toBe('/apps/item/a%20b');
  });
});
