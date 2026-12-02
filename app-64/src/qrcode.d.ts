/**
 * qrcode 的最小环境声明：上游包未带类型定义，这里只声明本项目实际用到的 toDataURL，
 * 避免引入 @types/qrcode 依赖，也避免把整个模块退化为 any。
 */
declare module 'qrcode' {
  interface QRCodeToDataURLOptions {
    width?: number;
    color?: {
      dark?: string;
      light?: string;
    };
  }

  const QRCode: {
    toDataURL(text: string, options?: QRCodeToDataURLOptions): Promise<string>;
  };

  export default QRCode;
}
