import { useCallback, useEffect, useRef, useState } from 'react';

const MAX_SECONDS = 60;

/**
 * 语音条录制 hook：MediaRecorder 封装，最长 60 秒自动停止。
 * stop() 正常结束回调 File（audio/webm 等），cancel() 丢弃录音。
 */
export function useVoiceRecorder(onComplete: (file: File) => void) {
  const [recording, setRecording] = useState(false);
  const [seconds, setSeconds] = useState(0);
  const [error, setError] = useState('');
  const recorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const timerRef = useRef<number | undefined>(undefined);
  const streamRef = useRef<MediaStream | null>(null);
  const discardRef = useRef(false);
  const onCompleteRef = useRef(onComplete);
  onCompleteRef.current = onComplete;

  const cleanup = useCallback(() => {
    if (timerRef.current) window.clearInterval(timerRef.current);
    timerRef.current = undefined;
    // 麦克风占用必须立即释放，否则浏览器保持录音指示灯
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    recorderRef.current = null;
    chunksRef.current = [];
    setRecording(false);
    setSeconds(0);
  }, []);

  const stop = useCallback(() => {
    const recorder = recorderRef.current;
    if (recorder && recorder.state === 'recording') recorder.stop();
  }, []);

  const cancel = useCallback(() => {
    discardRef.current = true;
    stop();
  }, [stop]);

  const start = useCallback(async () => {
    if (recorderRef.current) return;
    setError('');
    discardRef.current = false;
    let stream: MediaStream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch {
      setError('无法访问麦克风，请检查浏览器权限');
      return;
    }
    streamRef.current = stream;
    const recorder = new MediaRecorder(stream);
    recorderRef.current = recorder;
    chunksRef.current = [];
    recorder.ondataavailable = (e) => {
      if (e.data.size > 0) chunksRef.current.push(e.data);
    };
    recorder.onstop = () => {
      const blob = new Blob(chunksRef.current, { type: recorder.mimeType || 'audio/webm' });
      const discard = discardRef.current;
      cleanup();
      if (discard || blob.size === 0) return;
      const ext = blob.type.includes('mp4') ? 'm4a' : blob.type.includes('ogg') ? 'ogg' : 'webm';
      onCompleteRef.current(new File([blob], `voice-${Date.now()}.${ext}`, { type: blob.type }));
    };
    recorder.start();
    setRecording(true);
    timerRef.current = window.setInterval(() => {
      setSeconds((s) => {
        // 到达上限自动停止（stop 触发 onstop 回调）
        if (s + 1 >= MAX_SECONDS) stop();
        return s + 1;
      });
    }, 1000);
  }, [cleanup, stop]);

  useEffect(() => cleanup, [cleanup]);

  return { recording, seconds, error, start, stop, cancel };
}
