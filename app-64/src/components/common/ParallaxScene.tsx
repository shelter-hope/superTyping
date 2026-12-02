/**
 * 分层纸片视差：指针移动时各层按不同深度小幅位移，形成 2D 伪 3D 纵深。
 * 角色为单张水墨二次元插画，配合墨圆、竖排字、朱印等独立图层模拟多层纸片；
 * 仅在精确指针设备启用，触屏与 prefers-reduced-motion 下保持静态。
 */
import { useEffect, useRef, useState } from 'react';
import type { CSSProperties } from 'react';
import { cn } from '@/utils';

/** 本地水墨二次元插画：避免依赖外部生图服务，白底用正片叠底融入纸面 */
const CHARACTER_IMAGE = '/parallax-character.jpg';

type DepthStyle = CSSProperties & { '--depth': number };

export default function ParallaxScene({
  variant = 'hero',
  className,
}: {
  variant?: 'hero' | 'banner';
  className?: string;
}) {
  const rootRef = useRef<HTMLDivElement>(null);
  const [imageOk, setImageOk] = useState(true);
  const isCompact = variant === 'banner';

  useEffect(() => {
    const root = rootRef.current;
    if (!root) return;
    if (typeof window === 'undefined') return;
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    if (!window.matchMedia('(hover: hover) and (pointer: fine)').matches) return;

    let frame = 0;
    let targetX = 0;
    let targetY = 0;
    let currentX = 0;
    let currentY = 0;

    const tick = () => {
      currentX += (targetX - currentX) * 0.08;
      currentY += (targetY - currentY) * 0.08;
      root.style.setProperty('--parallax-x', currentX.toFixed(4));
      root.style.setProperty('--parallax-y', currentY.toFixed(4));
      // 收敛到阈值内就停帧，静止时不空转 rAF
      if (Math.abs(targetX - currentX) > 0.001 || Math.abs(targetY - currentY) > 0.001) {
        frame = requestAnimationFrame(tick);
      } else {
        frame = 0;
      }
    };

    const start = () => {
      if (!frame) frame = requestAnimationFrame(tick);
    };

    const onMove = (event: PointerEvent) => {
      // 以视口中心归一化，整页移动都能带动场景，不要求光标落在容器内
      targetX = Math.max(-1, Math.min(1, (event.clientX / window.innerWidth - 0.5) * 2));
      targetY = Math.max(-1, Math.min(1, (event.clientY / window.innerHeight - 0.5) * 2));
      start();
    };

    const onLeave = () => {
      targetX = 0;
      targetY = 0;
      start();
    };

    window.addEventListener('pointermove', onMove, { passive: true });
    document.addEventListener('pointerleave', onLeave);
    return () => {
      window.removeEventListener('pointermove', onMove);
      document.removeEventListener('pointerleave', onLeave);
      if (frame) cancelAnimationFrame(frame);
    };
  }, []);

  const depth = (value: number): DepthStyle => ({ '--depth': isCompact ? value * 0.6 : value });

  return (
    <div
      ref={rootRef}
      aria-hidden
      className={cn('parallax-scene relative overflow-hidden', className)}
    >
      {/* 远层：墨圆与十字准线 */}
      <div
        className={cn(
          'parallax-layer absolute rounded-full border border-foreground/20',
          isCompact ? 'top-[-12%] right-[18%] h-[180px] w-[180px]' : 'top-[6%] right-[16%] h-[260px] w-[260px] sm:h-[340px] sm:w-[340px]'
        )}
        style={depth(6)}
      />
      {!isCompact ? (
        <div
          className="parallax-layer absolute top-[22%] right-[28%] h-[160px] w-[160px] rounded-full border border-foreground/12"
          style={depth(9)}
        />
      ) : null}

      {/* 中远层：竖排字（窄幅横幅下省略，避免拥挤） */}
      {!isCompact ? (
        <span
          className="parallax-layer absolute top-[14%] right-[46%] font-serif text-[12px] leading-none tracking-[0.5em] text-muted-foreground/70 [writing-mode:vertical-rl]"
          style={depth(13)}
        >
          错过·重排·再战
        </span>
      ) : null}

      {/* 角色层：单张插画，纸色背景用正片叠底融入版面 */}
      {imageOk ? (
        <img
          src={CHARACTER_IMAGE}
          alt=""
          decoding="async"
          onError={() => setImageOk(false)}
          className={cn(
            'parallax-layer absolute right-[2%] h-[96%] w-auto max-w-none object-contain object-bottom opacity-90 mix-blend-multiply contrast-125 dark:invert dark:hue-rotate-180 dark:mix-blend-screen',
            isCompact ? 'bottom-0' : 'bottom-[15%]'
          )}
          style={depth(18)}
        />
      ) : (
        <div
          className="parallax-layer parallax-silhouette absolute right-[10%] bottom-0 h-[70%] w-[46%]"
          style={depth(18)}
        />
      )}

      {/* 近层：朱印与纸片线 */}
      {!isCompact ? (
        <div
          className="parallax-layer absolute right-[10%] bottom-[14%] flex h-12 w-12 items-center justify-center border-2 border-accent font-serif text-[15px] text-accent"
          style={depth(30)}
        >
          印
        </div>
      ) : null}
      {!isCompact ? (
        <>
          <span
            className="parallax-layer absolute top-[18%] left-[8%] h-px w-24 bg-foreground/25"
            style={depth(24)}
          />
          <span
            className="parallax-layer absolute top-[24%] left-[12%] h-px w-10 bg-accent/60"
            style={depth(34)}
          />
        </>
      ) : null}

      {/* 顶层：左侧纸色渐隐，保证标题可读；不参与位移 */}
      <div className="parallax-fade pointer-events-none absolute inset-0" />
    </div>
  );
}
