// @vitest-environment jsdom
/**
 * RemoteAppHost 测试：iframe 沙箱与路由 hash、HELLO 票据代换下发 CONTEXT、非法来源/版本静默丢弃、
 * 签发失败提示、登录失效 LOGOUT、宿主路由变化透传、应用内路由同步与高度自适应。
 * 票据服务与登录态 mock，消息用真实 remoteBridge 校验，覆盖安全边界与协议编排。
 */
import { MemoryRouter, useNavigate } from 'react-router-dom';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const auth = vi.hoisted(() => ({ user: { userId: 7 } as { userId?: number } | null }));
const services = vi.hoisted(() => ({ issueAppTicket: vi.fn(), exchangeAppTicket: vi.fn() }));

vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => ({ user: auth.user }) }));
vi.mock('@/services/workbench', () => ({
  issueAppTicket: services.issueAppTicket,
  exchangeAppTicket: services.exchangeAppTicket,
}));

import RemoteAppHost from './RemoteAppHost';
import type { WorkbenchAppManifest } from './types';

const ORIGIN = 'https://app.example.com';

function makeManifest(remote: boolean | object = true): WorkbenchAppManifest {
  return {
    id: 'demo',
    title: '演示应用',
    blurb: '远程应用',
    icon: 'box',
    order: 1,
    enabled: true,
    basePath: '/apps/demo',
    homePath: '/apps/demo',
    routes: [],
    remote:
      remote === false
        ? undefined
        : {
            entryUrl: `${ORIGIN}/index.html`,
            allowedOrigins: [ORIGIN],
            sandbox: 'iframe' as const,
            ...(typeof remote === 'object' ? remote : {}),
          },
  };
}

function NavButton() {
  const navigate = useNavigate();
  return (
    <button type="button" onClick={() => navigate('/apps/demo/b')}>
      切换路由
    </button>
  );
}

function renderHost(manifest = makeManifest(), initialEntry = '/apps/demo/a') {
  const view = render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <RemoteAppHost manifest={manifest} />
      <NavButton />
    </MemoryRouter>
  );
  const frame = view.container.querySelector('iframe') as HTMLIFrameElement;
  return { ...view, frame };
}

function dispatch(data: unknown, origin = ORIGIN) {
  window.dispatchEvent(new MessageEvent('message', { data, origin }));
}

// jsdom 在 iframe src 变化时会重建 contentWindow，导致针对具体窗口的 spy 失效；
// 这里用稳定替身承接所有出站消息，聚焦协议内容而非窗口生命周期。
let post: ReturnType<typeof vi.fn>;

beforeEach(() => {
  auth.user = { userId: 7 };
  services.issueAppTicket.mockReset().mockResolvedValue({ ticket: 'ticket-1' });
  services.exchangeAppTicket
    .mockReset()
    .mockResolvedValue({ accessToken: 'token-1', tokenType: 'Bearer', expiresIn: 600, scope: 'profile' });
  post = vi.fn();
  vi.spyOn(HTMLIFrameElement.prototype, 'contentWindow', 'get').mockReturnValue({
    postMessage: post,
  } as unknown as Window);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('workbench RemoteAppHost', () => {
  it('未声明 remote 的清单不渲染任何内容', () => {
    const { container } = render(
      <MemoryRouter initialEntries={['/apps/demo/a']}>
        <RemoteAppHost manifest={makeManifest(false)} />
      </MemoryRouter>
    );

    expect(container.innerHTML).toBe('');
  });

  it('按入口地址挂载沙箱 iframe 并透传当前子路由 hash', () => {
    const { frame } = renderHost();

    expect(frame.getAttribute('src')).toBe(`${ORIGIN}/index.html#/a`);
    expect(frame.getAttribute('sandbox')).toBe('allow-scripts allow-forms');
    expect(frame.getAttribute('referrerpolicy')).toBe('no-referrer');
    expect(frame.title).toBe('演示应用');
    expect(frame.style.height).toBe('640px');
    expect(screen.getByRole('region', { name: '演示应用（远程应用）' })).toBeTruthy();
  });

  it('收到合法 HELLO 后签发并换票，向应用源下发 CONTEXT', async () => {
    renderHost();

    act(() => dispatch({ type: 'HELLO', version: 1 }));

    await waitFor(() =>
      expect(post).toHaveBeenCalledWith(
        expect.objectContaining({
          type: 'CONTEXT',
          appId: 'demo',
          accessToken: 'token-1',
          tokenType: 'Bearer',
          expiresIn: 600,
          scope: 'profile',
          user: { userId: 7 },
        }),
        ORIGIN
      )
    );
    expect(services.issueAppTicket).toHaveBeenCalledTimes(1);
    expect(services.exchangeAppTicket).toHaveBeenCalledWith('ticket-1', 'demo');
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('来源不在白名单或协议版本不符时静默丢弃', async () => {
    renderHost();

    dispatch({ type: 'HELLO', version: 1 }, 'https://evil.example.com');
    dispatch({ type: 'HELLO', version: 2 }, ORIGIN);

    await act(async () => {
      await Promise.resolve();
    });
    expect(services.issueAppTicket).not.toHaveBeenCalled();
    expect(post).not.toHaveBeenCalled();
  });

  it('票据签发失败展示提示并记录告警', async () => {
    services.issueAppTicket.mockRejectedValue(new Error('boom'));
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    renderHost();

    act(() => dispatch({ type: 'HELLO', version: 1 }));

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toBe('会话票据签发失败，请在工作台重新进入应用。')
    );
    expect(warnSpy).toHaveBeenCalled();
  });

  it('登录态失效时通知 iframe 清理会话', () => {
    auth.user = { userId: 7 };
    const view = render(
      <MemoryRouter initialEntries={['/apps/demo/a']}>
        <RemoteAppHost manifest={makeManifest()} />
      </MemoryRouter>
    );
    expect(post).not.toHaveBeenCalled();

    auth.user = null;
    view.rerender(
      <MemoryRouter initialEntries={['/apps/demo/a']}>
        <RemoteAppHost manifest={makeManifest()} />
      </MemoryRouter>
    );

    expect(post).toHaveBeenCalledWith({ type: 'LOGOUT' }, ORIGIN);
  });

  it('宿主路由变化时向 iframe 透传新子路径', async () => {
    const { frame } = renderHost();

    fireEvent.click(screen.getByRole('button', { name: '切换路由' }));

    await waitFor(() => expect(post).toHaveBeenCalledWith({ type: 'ROUTE', path: '/b' }, ORIGIN));
    expect(frame.getAttribute('src')).toBe(`${ORIGIN}/index.html#/b`);
  });

  it('应用内 ROUTE 上报同步浏览器地址，RESIZE 调整高度', () => {
    const { frame } = renderHost();
    const replaceSpy = vi.spyOn(window.history, 'replaceState');

    act(() => dispatch({ type: 'ROUTE', path: '/x' }));
    expect(replaceSpy).toHaveBeenCalledWith(null, '', '/apps/demo/x');

    expect(frame.style.height).toBe('640px');
    act(() => dispatch({ type: 'RESIZE', height: 920 }));
    expect(frame.style.height).toBe('920px');
  });

  it('非法 ROUTE/RESIZE 与外部来源消息不改变宿主状态', async () => {
    const { frame } = renderHost();
    const replaceSpy = vi.spyOn(window.history, 'replaceState');

    dispatch({ type: 'ROUTE', path: 'relative' });
    dispatch({ type: 'RESIZE', height: -1 });
    dispatch({ type: 'RESIZE', height: 900 }, 'https://evil.example.com');

    await act(async () => {
      await Promise.resolve();
    });
    expect(replaceSpy).not.toHaveBeenCalled();
    expect(frame.style.height).toBe('640px');
  });
});
