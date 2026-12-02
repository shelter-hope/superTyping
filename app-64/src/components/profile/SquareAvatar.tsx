/**
 * 方框头像：姓名单字 + 发丝线边框。
 * 用于好友/会话等列表；与图片头像 UserAvatar 区分，不需要远程资源。
 */
export default function SquareAvatar({
  name,
  size = 'md',
}: {
  name?: string;
  size?: 'md' | 'sm';
}) {
  const box = size === 'md' ? 'h-10 w-10 text-[14px]' : 'h-8 w-8 text-[12px]';
  return (
    <span
      aria-hidden
      className={`flex shrink-0 items-center justify-center border border-border bg-muted font-serif text-foreground ${box}`}
    >
      {name?.[0]?.toUpperCase() || '?'}
    </span>
  );
}
