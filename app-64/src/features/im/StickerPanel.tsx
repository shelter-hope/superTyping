/**
 * 表情面板：内置 emoji 与「我的表情包」（后端收藏，kind=8 附件）双标签。
 * 我的标签支持上传（png/gif/webp ≤1MB）、移除与发送。
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { Loader2, Plus, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import type { StickerDTO } from '@/types/database';
import { addSticker, getStickers, removeSticker, uploadAttachment } from '@/services/social';
import { STICKERS } from './stickers';
import { useAttachmentObjectUrl } from './attachmentBlob';

const FILE_HINT = '支持 png / gif / webp，≤1MB';

function StickerThumb({
  sticker,
  onPick,
  onRemove,
}: {
  sticker: StickerDTO;
  onPick: (s: StickerDTO) => void;
  onRemove: (s: StickerDTO) => void;
}) {
  const url = useAttachmentObjectUrl(String(sticker.attachmentId));
  return (
    <div className="group relative">
      <button
        type="button"
        onClick={() => onPick(sticker)}
        className="flex h-14 w-14 items-center justify-center border border-transparent transition-colors hover:border-border"
        title="发送"
      >
        {url ? (
          <img src={url} alt="自定义表情" className="h-12 w-12 object-contain" />
        ) : (
          <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
        )}
      </button>
      <button
        type="button"
        onClick={() => onRemove(sticker)}
        className="absolute -right-1 -top-1 hidden h-5 w-5 items-center justify-center border border-border bg-background text-muted-foreground hover:text-destructive group-hover:flex"
        title="从我的表情包移除"
      >
        <Trash2 className="h-3 w-3" />
      </button>
    </div>
  );
}

export function StickerPanel({
  onPick,
  onClose,
}: {
  onPick: (content: string, type: string) => void;
  onClose: () => void;
}) {
  const [tab, setTab] = useState<'built-in' | 'mine'>('built-in');
  const [stickers, setStickers] = useState<StickerDTO[]>([]);
  const [loadingMine, setLoadingMine] = useState(false);
  const [uploading, setUploading] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);

  const loadMine = useCallback(async () => {
    setLoadingMine(true);
    try {
      setStickers(await getStickers());
    } catch (error) {
      console.error('加载表情包失败:', error);
    } finally {
      setLoadingMine(false);
    }
  }, []);

  useEffect(() => {
    if (tab === 'mine') loadMine();
  }, [tab, loadMine]);

  async function handleUpload(file: File) {
    setUploading(true);
    try {
      const uploaded = await uploadAttachment(file, 8);
      await addSticker(uploaded.id);
      await loadMine();
    } catch (error) {
      console.error('上传表情失败:', error);
    } finally {
      setUploading(false);
    }
  }

  async function handleRemove(sticker: StickerDTO) {
    try {
      await removeSticker(sticker.id);
      setStickers((prev) => prev.filter((s) => s.id !== sticker.id));
    } catch (error) {
      console.error('移除表情失败:', error);
    }
  }

  return (
    <div className="absolute bottom-full left-0 z-10 mb-2 w-[320px] border border-border bg-background p-3 shadow-lg">
      <div className="flex items-center justify-between border-b border-border pb-2">
        <div className="flex gap-4">
          <button
            type="button"
            className={`label-mono text-[10px] ${tab === 'built-in' ? 'text-foreground' : 'text-muted-foreground'}`}
            onClick={() => setTab('built-in')}
          >
            内置
          </button>
          <button
            type="button"
            className={`label-mono text-[10px] ${tab === 'mine' ? 'text-foreground' : 'text-muted-foreground'}`}
            onClick={() => setTab('mine')}
          >
            我的表情包
          </button>
        </div>
        <button type="button" className="label-mono text-[10px] text-muted-foreground hover:text-foreground" onClick={onClose}>
          关闭
        </button>
      </div>

      {tab === 'built-in' ? (
        <div className="grid max-h-[240px] grid-cols-8 gap-1 overflow-y-auto pt-2">
          {STICKERS.map((s) => (
            <button
              key={s.id}
              type="button"
              onClick={() => {
                onPick(s.char, 'emoji');
                onClose();
              }}
              className="flex h-9 w-9 items-center justify-center text-[18px] transition-transform hover:scale-110"
            >
              {s.char}
            </button>
          ))}
        </div>
      ) : (
        <div className="pt-2">
          <div className="flex items-center justify-between gap-2 pb-2">
            <span className="text-[11px] text-muted-foreground">{FILE_HINT}</span>
            <Button
              variant="outline"
              size="sm"
              className="h-7 rounded-none px-2 text-[11px]"
              disabled={uploading}
              onClick={() => fileRef.current?.click()}
            >
              {uploading ? <Loader2 className="mr-1 h-3 w-3 animate-spin" /> : <Plus className="mr-1 h-3 w-3" />}
              上传
            </Button>
            <input
              ref={fileRef}
              type="file"
              accept=".png,.gif,.webp,image/png,image/gif,image/webp"
              className="hidden"
              onChange={(e) => {
                const file = e.target.files?.[0];
                e.target.value = '';
                if (file) handleUpload(file);
              }}
            />
          </div>
          {loadingMine ? (
            <div className="flex h-20 items-center justify-center">
              <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
            </div>
          ) : stickers.length === 0 ? (
            <p className="py-8 text-center text-[12px] text-muted-foreground">还没有收藏表情包，点右上角上传。</p>
          ) : (
            <div className="grid max-h-[240px] grid-cols-4 gap-1 overflow-y-auto">
              {stickers.map((s) => (
                <StickerThumb
                  key={s.id}
                  sticker={s}
                  onPick={(item) => {
                    onPick(String(item.attachmentId), 'sticker');
                    onClose();
                  }}
                  onRemove={handleRemove}
                />
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
