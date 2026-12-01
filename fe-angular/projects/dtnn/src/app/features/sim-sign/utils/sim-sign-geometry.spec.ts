import type { SignFrame } from '../dto/sim-sign.dto';
import {
  clampFrame,
  defaultFrame,
  frameForTemplate,
  frameFromPdfRect,
  frameToPdfRect,
  MIN_FRAME_WIDTH,
  moveFrame,
  resizeFrame,
  type ViewportLike,
} from './sim-sign-geometry';

/**
 * Viewport dựng từ `transform` THẬT do pdf.js 6.3.289 sinh ra (scale 1.5, đo bằng `page.getViewport` trên PDF có
 * /Rotate và MediaBox lệch gốc) — spec không cần tải pdf.js nhưng vẫn kiểm đúng phép đổi của nó.
 */
function viewport(width: number, height: number, t: number[], scale = 1.5): ViewportLike {
  const [a, b, c, d, e, f] = t;
  const det = a * d - b * c;
  return {
    width,
    height,
    scale,
    convertToViewportPoint: (x, y) => [a * x + c * y + e, b * x + d * y + f],
    convertToPdfPoint: (X, Y) => [(d * (X - e) - c * (Y - f)) / det, (-b * (X - e) + a * (Y - f)) / det],
  };
}

const PAGES = {
  r0: viewport(892.5, 1263, [1.5, 0, 0, -1.5, 0, 1263]),
  r90: viewport(1263, 892.5, [0, 1.5, 1.5, 0, 0, 0]),
  r270Offset: viewport(1263, 892.5, [0, -1.5, -1.5, 0, 1293, 907.5]),
  r180: viewport(1263, 892.5, [-1.5, 0, 0, 1.5, 1263, 0]),
};

describe('sim-sign-geometry', () => {
  describe('frameToPdfRect (viewport -> point PDF, ĐT §9.4/§10)', () => {
    it('trang thẳng: gốc dưới trái, làm tròn xuống', () => {
      expect(frameToPdfRect(PAGES.r0, { x: 150, y: 1000, w: 300, h: 90 })).toEqual([100, 115, 300, 175]);
    });

    it('trang xoay 90: hai góc đổi chiều nhưng rect vẫn x1<x2, y1<y2', () => {
      expect(frameToPdfRect(PAGES.r90, { x: 75, y: 150, w: 150, h: 75 })).toEqual([100, 50, 150, 150]);
    });

    it('trang xoay 180', () => {
      const [x1, y1, x2, y2] = frameToPdfRect(PAGES.r180, { x: 150, y: 150, w: 300, h: 150 });
      expect(x1).toBeLessThan(x2);
      expect(y1).toBeLessThan(y2);
      expect([x1, y1, x2, y2]).toEqual([542, 100, 742, 200]);
    });

    it('MediaBox lệch gốc + xoay 270 không cần quy đổi px×72/96', () => {
      const [x1, y1, x2, y2] = frameToPdfRect(PAGES.r270Offset, { x: 150, y: 75, w: 300, h: 150 });
      expect(x1).toBeGreaterThanOrEqual(10); // MediaBox [10 20 605 862]
      expect(y1).toBeGreaterThanOrEqual(20);
      expect(x2).toBeLessThanOrEqual(605);
      expect(y2).toBeLessThanOrEqual(862);
      expect(x2 - x1).toBe(100); // 150px / 1.5
      expect(y2 - y1).toBe(200); // 300px / 1.5
    });

    for (const [name, vp] of Object.entries(PAGES)) {
      it(`khứ hồi viewport -> pdf -> viewport lệch ≤ 1 point (${name})`, () => {
        const frame: SignFrame = { x: 210, y: 120, w: 240, h: 100 };
        const [x1, y1, x2, y2] = frameToPdfRect(vp, frame);
        const back = frameFromPdfRect(vp, x1, y1, x2, y2);
        const tolerance = 1.5 * vp.scale;
        expect(Math.abs(back.x - frame.x)).toBeLessThanOrEqual(tolerance);
        expect(Math.abs(back.y - frame.y)).toBeLessThanOrEqual(tolerance);
        expect(Math.abs(back.w - frame.w)).toBeLessThanOrEqual(tolerance);
        expect(Math.abs(back.h - frame.h)).toBeLessThanOrEqual(tolerance);
      });
    }
  });

  describe('frameFromPdfRect (viTri của BE)', () => {
    it('đặt khung đúng chỗ trên trang thẳng', () => {
      expect(frameFromPdfRect(PAGES.r0, 100, 115, 300, 175)).toEqual({ x: 150, y: 1263 - 175 * 1.5, w: 300, h: 90 });
    });

    it('hai góc ngược thứ tự (trang xoay) vẫn ra khung dương', () => {
      expect(frameFromPdfRect(PAGES.r90, 100, 50, 150, 150)).toEqual({ x: 75, y: 150, w: 150, h: 75 });
    });
  });

  describe('frameForTemplate (ĐT §9.2)', () => {
    const vp = PAGES.r0;
    const at: SignFrame = { x: 50, y: 100, w: 10, h: 10 };

    it('cỡ = width × height × 0,75 point × scale, giữ góc trên trái', () => {
      const f = frameForTemplate(vp, { width: 270, height: 58 }, at);
      expect(f.x).toBe(50);
      expect(f.y).toBe(100);
      expect(f.w).toBeCloseTo(270 * 0.75 * 1.5, 5);
      expect(f.h).toBeCloseTo(58 * 0.75 * 1.5, 5);
    });

    it('quá 60% bề rộng trang thì thu nhỏ giữ tỉ lệ', () => {
      const f = frameForTemplate(vp, { width: 1000, height: 200 }, at);
      expect(f.w).toBeCloseTo(vp.width * 0.6, 5);
      expect(f.w / f.h).toBeCloseTo(5, 5);
    });

    it('mẫu không khai kích thước thì theo ảnh', () => {
      const f = frameForTemplate(vp, { width: null, height: null }, at, { width: 400, height: 100 });
      expect(f.w / f.h).toBeCloseTo(4, 5);
      expect(f.w).toBeCloseTo(400 * 0.75 * 1.5, 5);
    });

    it('khung tràn mép phải thì kéo vào trong trang', () => {
      const f = frameForTemplate(vp, { width: 270, height: 58 }, { ...at, x: vp.width - 20 });
      expect(f.x + f.w).toBeLessThanOrEqual(vp.width);
    });
  });

  describe('thao tác kéo thả', () => {
    const vp = PAGES.r0;
    const frame: SignFrame = { x: 100, y: 100, w: 200, h: 100 };

    it('kéo không ra ngoài trang', () => {
      const left = moveFrame(vp, frame, -500, -500);
      expect(left.x).toBe(0);
      expect(left.y).toBe(0);
      const right = moveFrame(vp, frame, 99999, 99999);
      expect(right.x + right.w).toBe(vp.width);
      expect(right.y + right.h).toBe(vp.height);
    });

    it('đổi cỡ góc dưới phải giữ tỉ lệ và neo góc trên trái', () => {
      const f = resizeFrame(vp, frame, 'br', 100);
      expect(f.x).toBe(100);
      expect(f.y).toBe(100);
      expect(f.w).toBe(300);
      expect(f.w / f.h).toBeCloseTo(2, 5);
    });

    it('đổi cỡ góc trên trái neo góc dưới phải', () => {
      const f = resizeFrame(vp, frame, 'tl', -50);
      expect(f.x + f.w).toBeCloseTo(300, 5);
      expect(f.y + f.h).toBeCloseTo(200, 5);
      expect(f.w).toBe(250);
    });

    it('không nhỏ hơn 80 px rộng', () => {
      expect(resizeFrame(vp, frame, 'br', -1000).w).toBe(MIN_FRAME_WIDTH);
      expect(resizeFrame(vp, frame, 'tl', 1000).w).toBe(MIN_FRAME_WIDTH);
    });

    it('không lớn quá trang', () => {
      const f = resizeFrame(vp, frame, 'br', 99999);
      expect(f.x + f.w).toBeLessThanOrEqual(vp.width);
      expect(f.y + f.h).toBeLessThanOrEqual(vp.height);
    });

    it('clampFrame kéo vào trang, giữ nguyên cỡ nếu vừa (khung viTri/mẫu nhỏ hơn 80 px không bị nâng)', () => {
      const f = clampFrame(vp, { x: -30, y: -30, w: 60, h: 20 });
      expect(f).toEqual({ x: 0, y: 0, w: 60, h: 20 });
    });

    it('clampFrame thu nhỏ giữ tỉ lệ khi khung lớn hơn trang', () => {
      const f = clampFrame(vp, { x: 0, y: 0, w: vp.width * 2, h: vp.width });
      expect(f.w).toBeLessThanOrEqual(vp.width);
      expect(f.h).toBeLessThanOrEqual(vp.height);
      expect(f.w / f.h).toBeCloseTo(2, 5);
    });

    it('khung mặc định nằm trong trang', () => {
      const f = defaultFrame(vp);
      expect(f.x).toBeGreaterThanOrEqual(0);
      expect(f.x + f.w).toBeLessThanOrEqual(vp.width);
      expect(f.y + f.h).toBeLessThanOrEqual(vp.height);
    });
  });
});
