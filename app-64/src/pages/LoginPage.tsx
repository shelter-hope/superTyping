// 登录页面：左宣言 / 右表单（发丝线分隔，无卡片阴影）
import { useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useToast } from '@/hooks/use-toast';
import { Loader2 } from 'lucide-react';

export default function LoginPage() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  // MFA 第二步：mfaToken 非空即表示密码已通过，当前只差验证码
  const [mfaToken, setMfaToken] = useState('');
  const [mfaCode, setMfaCode] = useState('');
  const [recoveryMode, setRecoveryMode] = useState(false);
  const submittingRef = useRef(false);
  const { signIn, verifyMfaSignIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { toast } = useToast();

  /** 回跳登录前被拦截的来源地址；只接受站内绝对路径，避免开放重定向（F-08） */
  function redirectTarget(): string {
    const from = (location.state as { from?: string } | null)?.from;
    return from && from.startsWith('/') && !from.startsWith('//') ? from : '/';
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (submittingRef.current) return;

    if (!username || !password) {
      toast({
        title: '请填写完整信息',
        description: '用户名和密码不能为空',
        variant: 'destructive',
      });
      return;
    }

    submittingRef.current = true;
    setLoading(true);
    try {
      const result = await signIn(username, password);
      if (result.mfaRequired && result.mfaToken) {
        setMfaToken(result.mfaToken);
        setMfaCode('');
        toast({
          title: '需要二次验证',
          description: '请输入认证器 App 中的 6 位验证码，或使用一次性恢复码。',
        });
        return;
      }
      toast({
        title: '登录成功',
        description: '欢迎回来！',
      });
      if (result.mfaEnrollmentRequired) {
        toast({
          title: '请先启用双因素认证',
          description: '当前角色要求启用双因素认证，绑定后才能继续使用。',
        });
        navigate('/settings', { replace: true });
        return;
      }
      navigate(redirectTarget(), { replace: true });
    } catch (error) {
      toast({
        title: '登录失败',
        description: error instanceof Error ? error.message : '用户名或密码错误',
        variant: 'destructive',
      });
    } finally {
      submittingRef.current = false;
      setLoading(false);
    }
  }

  async function handleMfaSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (submittingRef.current) return;
    if (!mfaCode.trim()) {
      toast({
        title: '请输入验证码',
        description: recoveryMode ? '请输入一次性恢复码' : '请输入 6 位数字验证码',
        variant: 'destructive',
      });
      return;
    }

    submittingRef.current = true;
    setLoading(true);
    try {
      await verifyMfaSignIn(mfaToken, mfaCode.trim());
      toast({ title: '登录成功', description: '欢迎回来！' });
      navigate(redirectTarget(), { replace: true });
    } catch (error) {
      toast({
        title: '验证失败',
        description: error instanceof Error ? error.message : '验证码错误或已过期',
        variant: 'destructive',
      });
    } finally {
      submittingRef.current = false;
      setLoading(false);
    }
  }

  function backToCredentials() {
    setMfaToken('');
    setMfaCode('');
    setRecoveryMode(false);
  }

  return (
    <div className="container grid min-h-[calc(100vh-9rem)] items-center gap-14 py-14 lg:grid-cols-12 lg:gap-8">
      <div className="lg:col-span-6">
        <p className="section-eyebrow">账户 · sign in</p>
        <h1 className="mt-8 display-serif text-[clamp(2.3rem,4.6vw,3.5rem)] leading-[1.08] tracking-[-0.01em]">
          欢迎回来
        </h1>
        <p className="mt-6 max-w-md text-[14px] leading-[2] text-muted-foreground">
          档案还在原处：难度、弱点字符、遗传代数都按上一次结算继续。你只需要把手放回键盘上。
        </p>

        <div className="mt-10 max-w-md border-t border-border pt-6">
          <p className="label-mono mb-3 text-[12px]">本地演示账号</p>
          <dl className="space-y-2 text-[12.5px]">
            <div className="flex items-baseline gap-4">
              <dt className="mono-num w-16 text-muted-foreground">普通</dt>
              <dd className="mono-num">test / test123</dd>
            </div>
            <div className="flex items-baseline gap-4">
              <dt className="mono-num w-16 text-muted-foreground">管理员</dt>
              <dd className="mono-num">admin / admin123</dd>
            </div>
          </dl>
        </div>
      </div>

      <div className="lg:col-span-5 lg:col-start-8">
        <form
          onSubmit={mfaToken ? handleMfaSubmit : handleSubmit}
          className="border border-border bg-card p-7 sm:p-9"
          noValidate
        >
          <div className="flex items-baseline justify-between border-b border-border pb-4">
            <p className="display-serif text-[15px]">{mfaToken ? '二次验证' : '登录'}</p>
            <span className="label-mono text-[12px]">{mfaToken ? 'mfa · totp' : 'session'}</span>
          </div>

          {mfaToken ? (
            <div className="mt-7 space-y-6">
              <p className="text-[12.5px] leading-[1.8] text-muted-foreground">
                密码已通过。请打开认证器 App 输入当前 6 位验证码；设备丢失时可改用一次性恢复码。
              </p>
              <div className="space-y-2">
                <Label htmlFor="mfa-code" className="label-mono text-[12px]">
                  {recoveryMode ? '一次性恢复码' : '验证码'}
                </Label>
                <Input
                  id="mfa-code"
                  type="text"
                  inputMode={recoveryMode ? 'text' : 'numeric'}
                  placeholder={recoveryMode ? '例如 ABCD-EFGH' : '6 位数字'}
                  value={mfaCode}
                  onChange={(e) => setMfaCode(e.target.value)}
                  disabled={loading}
                  autoComplete="one-time-code"
                  maxLength={recoveryMode ? 32 : 6}
                  autoFocus
                />
              </div>
              <div className="flex flex-wrap items-center justify-between gap-3 text-[12px]">
                <button
                  type="button"
                  onClick={() => {
                    setRecoveryMode((current) => !current);
                    setMfaCode('');
                  }}
                  className="text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent"
                >
                  {recoveryMode ? '使用验证器验证码' : '使用一次性恢复码'}
                </button>
                <button
                  type="button"
                  onClick={backToCredentials}
                  className="text-muted-foreground underline underline-offset-4"
                >
                  返回重新登录
                </button>
              </div>
            </div>
          ) : (
            <div className="mt-7 space-y-6">
              <div className="space-y-2">
                <Label htmlFor="username" className="label-mono text-[12px]">
                  用户名
                </Label>
                <Input
                  id="username"
                  type="text"
                  placeholder="请输入用户名"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  disabled={loading}
                  autoComplete="username"
                />
              </div>
              <div className="space-y-2">
                <Label htmlFor="password" className="label-mono text-[12px]">
                  密码
                </Label>
                <Input
                  id="password"
                  type="password"
                  placeholder="请输入密码"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={loading}
                  autoComplete="current-password"
                />
              </div>
            </div>
          )}

          <Button type="submit" size="lg" className="mt-8 w-full" disabled={loading}>
            {loading && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
            {mfaToken ? '验证并登录' : '登录'}
          </Button>

          {mfaToken ? null : (
            <>
              <p className="mt-4 text-center text-[12px] leading-[1.8] text-muted-foreground">
                登录即表示你已阅读并同意
                <Link to="/legal/terms" className="mx-1 text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent">
                  《用户协议》
                </Link>
                与
                <Link to="/legal/privacy" className="ml-1 text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent">
                  《隐私政策》
                </Link>
              </p>

              <p className="mt-6 text-center text-[12px] text-muted-foreground">
                还没有账号？{' '}
                <Link
                  to="/register"
                  className="text-foreground underline decoration-accent decoration-2 underline-offset-4 hover:text-accent"
                >
                  立即注册
                </Link>
              </p>
            </>
          )}
        </form>
      </div>
    </div>
  );
}
