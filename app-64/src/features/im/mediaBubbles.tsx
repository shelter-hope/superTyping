import { useRef, useState } from 'react';
import { Pause, Play } from 'lucide-react';
import { useAttachmentObjectUrl } from './attachmentBlob';

/** 语音条气泡：拉取附件 blob 播放，时长取自音频元数据。 */
export function VoiceBubble({ attachmentId, mine }: { attachmentId: string; mine: boolean }) {
  const url = useAttachmentObjectUrl(attachmentId);
  const audioRef = useRef<HTMLAudioElement>(null);
  const [playing, setPlaying] = useState(false);
  const [duration, setDuration] = useState(0);

  function toggle() {
    const audio = audioRef.current;
    if (!audio) return;
    if (playing) audio.pause();
    else void audio.play().catch(() => setPlaying(false));
  }

  return (
    <button
      type="button"
      onClick={toggle}
      disabled={!url}
      className={`flex min-w-[130px] items-center gap-3 text-[13px] ${mine ? 'text-background' : 'text-foreground'}`}
      title={url ? '播放语音' : '加载中'}
    >
      {playing ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
      <span className="flex-1 border-b border-dotted border-current/40 pb-0.5 text-left">
        {duration ? `${Math.round(duration)}″` : '语音'}
      </span>
      {url && (
        <audio
          ref={audioRef}
          src={url}
          preload="metadata"
          className="hidden"
          onLoadedMetadata={(e) => setDuration(e.currentTarget.duration || 0)}
          onPlay={() => setPlaying(true)}
          onPause={() => setPlaying(false)}
          onEnded={() => setPlaying(false)}
        />
      )}
    </button>
  );
}

/** 自定义表情包消息：按附件 id 拉取图片。 */
export function StickerImage({ attachmentId }: { attachmentId: string }) {
  const url = useAttachmentObjectUrl(attachmentId);
  if (!url) return <span className="text-sm text-muted-foreground">表情加载中</span>;
  return <img src={url} alt="自定义表情" className="h-20 w-20 object-contain" />;
}
