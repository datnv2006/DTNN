import type { SignatureTemplate, SignFrame } from '../dto/sim-sign.dto';

/** Phần của `PageViewport` (pdf.js) mà phép tính khung dùng — tách ra để spec không cần tải pdf.js. */
export interface ViewportLike {
  width: number;
  height: number;
  scale: number;
  convertToPdfPoint(x: number, y: number): number[];
  convertToViewportPoint(x: number, y: number): number[];
}

export type PdfRect = [number, number, number, number];
export type ResizeHandle = 'tl' | 'br';

/** Khung rộng tối thiểu (px màn hình) — ĐT §9.1. */
export const MIN_FRAME_WIDTH = 80;
/** Mẫu quá 60% bề rộng trang thì thu nhỏ — ĐT §9.2. */
export const MAX_TEMPLATE_WIDTH_RATIO = 0.6;
/** 1 px (96 DPI) = 0,75 point — ĐT §10. */
export const PX_TO_PT = 0.75;
/** Cỡ mẫu khi mẫu không khai width/height và không đọc được ảnh (ví dụ mẫu của ĐT §7.3). */
export const FALLBACK_TEMPLATE_PX = { width: 270, height: 58 } as const;
const DEFAULT_MARGIN_PX = 24;

const clamp = (v: number, min: number, max: number): number => Math.min(Math.max(v, min), Math.max(min, max));

/**
 * Hai góc khung (px màn hình, gốc trên trái) → point PDF gốc, làm tròn xuống — đúng mã mẫu ĐT §9.4.
 * `convertToPdfPoint` tự xử lý trang xoay và MediaBox lệch gốc; KHÔNG tự quy đổi px × 72 / 96.
 */
export function frameToPdfRect(vp: ViewportLike, f: SignFrame): PdfRect {
  const [ax, ay] = vp.convertToPdfPoint(f.x, f.y);
  const [bx, by] = vp.convertToPdfPoint(f.x + f.w, f.y + f.h);
  const x1 = Math.floor(Math.min(ax, bx));
  const y1 = Math.floor(Math.min(ay, by));
  return [x1, y1, x1 + Math.floor(Math.abs(bx - ax)), y1 + Math.floor(Math.abs(by - ay))];
}

/** `viTri` (point PDF) → khung trên viewport; hai góc có thể đảo chiều khi trang xoay nên lấy min/max. */
export function frameFromPdfRect(vp: ViewportLike, x1: number, y1: number, x2: number, y2: number): SignFrame {
  const [ax, ay] = vp.convertToViewportPoint(x1, y1);
  const [bx, by] = vp.convertToViewportPoint(x2, y2);
  return clampFrame(vp, { x: Math.min(ax, bx), y: Math.min(ay, by), w: Math.abs(bx - ax), h: Math.abs(by - ay) });
}

/**
 * Đưa khung vào trong trang: dời cho khỏi tràn, chỉ thu nhỏ (giữ tỉ lệ) khi lớn hơn cả trang. KHÔNG nâng cỡ lên
 * MIN_FRAME_WIDTH: khung theo `viTri` của BE / theo mẫu phải đúng cỡ đề xuất; mức tối thiểu chỉ áp khi người dùng đổi cỡ.
 */
export function clampFrame(vp: ViewportLike, f: SignFrame): SignFrame {
  const ratio = f.h > 0 && f.w > 0 ? f.w / f.h : FALLBACK_TEMPLATE_PX.width / FALLBACK_TEMPLATE_PX.height;
  const w = Math.min(f.w > 0 ? f.w : FALLBACK_TEMPLATE_PX.width, vp.width, vp.height * ratio);
  const h = w / ratio;
  return { x: clamp(f.x, 0, vp.width - w), y: clamp(f.y, 0, vp.height - h), w, h };
}

/** Khung mặc định khi `viTri` không có: góc dưới phải trang, cỡ mẫu ví dụ. */
export function defaultFrame(vp: ViewportLike): SignFrame {
  const w = FALLBACK_TEMPLATE_PX.width * PX_TO_PT * vp.scale;
  const h = FALLBACK_TEMPLATE_PX.height * PX_TO_PT * vp.scale;
  return clampFrame(vp, { x: vp.width - w - DEFAULT_MARGIN_PX, y: vp.height - h - DEFAULT_MARGIN_PX, w, h });
}

/**
 * Cỡ khung theo mẫu: width × height (px) × 0,75 = point, × scale = px màn hình; quá 60% bề rộng trang thì thu nhỏ
 * giữ tỉ lệ. Giữ góc trên trái của khung hiện có (rồi đưa vào trong trang).
 * `natural` = cỡ ảnh, dùng khi mẫu để trống width/height ("theo ảnh").
 */
export function frameForTemplate(
  vp: ViewportLike,
  template: Pick<SignatureTemplate, 'width' | 'height'>,
  current: SignFrame,
  natural?: { width: number; height: number } | null,
): SignFrame {
  const wPx = template.width ?? natural?.width ?? FALLBACK_TEMPLATE_PX.width;
  const hPx = template.height ?? natural?.height ?? FALLBACK_TEMPLATE_PX.height;
  let w = wPx * PX_TO_PT * vp.scale;
  let h = hPx * PX_TO_PT * vp.scale;
  const maxW = vp.width * MAX_TEMPLATE_WIDTH_RATIO;
  if (w > maxW) {
    h = (h * maxW) / w;
    w = maxW;
  }
  return clampFrame(vp, { x: current.x, y: current.y, w, h });
}

export function moveFrame(vp: ViewportLike, f: SignFrame, dx: number, dy: number): SignFrame {
  return { ...f, x: clamp(f.x + dx, 0, vp.width - f.w), y: clamp(f.y + dy, 0, vp.height - f.h) };
}

/**
 * Đổi cỡ ở góc trên trái (`tl`, neo góc dưới phải) hoặc dưới phải (`br`, neo góc trên trái), giữ tỉ lệ.
 * Chỉ dùng độ dời ngang `dx` để quyết định chiều rộng mới.
 */
export function resizeFrame(vp: ViewportLike, f: SignFrame, handle: ResizeHandle, dx: number): SignFrame {
  const ratio = f.w / f.h;
  const anchorX = handle === 'tl' ? f.x + f.w : f.x;
  const anchorY = handle === 'tl' ? f.y + f.h : f.y;
  const room = handle === 'tl' ? Math.min(anchorX, anchorY * ratio) : Math.min(vp.width - anchorX, (vp.height - anchorY) * ratio);
  const wanted = handle === 'tl' ? f.w - dx : f.w + dx;
  const w = clamp(wanted, Math.min(MIN_FRAME_WIDTH, room), room);
  const h = w / ratio;
  return handle === 'tl' ? { x: anchorX - w, y: anchorY - h, w, h } : { x: anchorX, y: anchorY, w, h };
}
