import { describe, expect, it } from 'vitest';
import { backendBaseUrl, resolveBackendAssetUrl } from './client';

/** 附件地址归一化：后端可能返回绝对地址、带/不带 /uploads 前缀或仅文件名（F-25）。 */
describe('resolveBackendAssetUrl', () => {
  it('空值返回空串', () => {
    expect(resolveBackendAssetUrl(undefined)).toBe('');
    expect(resolveBackendAssetUrl('')).toBe('');
  });

  it('绝对地址与内联资源原样返回', () => {
    expect(resolveBackendAssetUrl('https://cdn.example.com/a.png')).toBe('https://cdn.example.com/a.png');
    expect(resolveBackendAssetUrl('//cdn.example.com/a.png')).toBe('//cdn.example.com/a.png');
    expect(resolveBackendAssetUrl('data:image/png;base64,abc')).toBe('data:image/png;base64,abc');
    expect(resolveBackendAssetUrl('blob:http://localhost/abc')).toBe('blob:http://localhost/abc');
  });

  it('不重复拼接 uploads 前缀', () => {
    expect(resolveBackendAssetUrl('/uploads/a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
    expect(resolveBackendAssetUrl('uploads/a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
    expect(resolveBackendAssetUrl('a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
  });
});
