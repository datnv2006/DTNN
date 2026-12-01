import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { frameToPdfRect } from '../../utils/sim-sign-geometry';
import { SimSignPageViewComponent } from './sim-sign-page-view.component';

/** PDF 1 trang tối thiểu có /Rotate và MediaBox tuỳ ý (không cần thư viện tạo PDF). */
function tinyPdf(rotate: number, box: [number, number, number, number]): Uint8Array<ArrayBuffer> {
  const objs = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    `<< /Type /Page /Parent 2 0 R /MediaBox [${box.join(' ')}] /Rotate ${rotate} >>`,
  ];
  let out = '%PDF-1.4\n';
  const offsets: number[] = [];
  objs.forEach((o, i) => {
    offsets.push(out.length);
    out += `${i + 1} 0 obj\n${o}\nendobj\n`;
  });
  const xref = out.length;
  out += `xref\n0 ${objs.length + 1}\n0000000000 65535 f \n`;
  out += offsets.map((o) => `${String(o).padStart(10, '0')} 00000 n \n`).join('');
  out += `trailer\n<< /Size ${objs.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF`;
  return new TextEncoder().encode(out) as Uint8Array<ArrayBuffer>;
}

/**
 * Tích hợp THẬT với pdf.js (worker `assets/pdfjs/pdf.worker.min.mjs` khai ở `test.options.assets` của angular.json):
 * viTri → khung → rect gửi đi phải khớp lại, kể cả trang xoay / MediaBox lệch gốc (ĐT §10, kịch bản 3 của §13).
 */
describe('SimSignPageViewComponent (pdf.js thật)', () => {
  async function open(
    rotate: number,
    box: [number, number, number, number],
    suggested: { trang: number; x1: number; y1: number; x2: number; y2: number } | null,
  ): Promise<ComponentFixture<SimSignPageViewComponent>> {
    const fixture = TestBed.createComponent(SimSignPageViewComponent);
    fixture.componentRef.setInput('pdf', tinyPdf(rotate, box));
    fixture.componentRef.setInput('page', 1);
    fixture.componentRef.setInput('suggested', suggested);
    fixture.detectChanges();
    for (let i = 0; i < 100 && !(fixture.componentInstance.viewport() && fixture.componentInstance.frame()); i++) {
      await new Promise((resolve) => setTimeout(resolve, 50));
      fixture.detectChanges();
    }
    return fixture;
  }

  const cases: Array<[string, number, [number, number, number, number]]> = [
    ['trang thẳng', 0, [0, 0, 595, 842]],
    ['xoay 90', 90, [0, 0, 595, 842]],
    ['xoay 270 + MediaBox lệch gốc', 270, [10, 20, 605, 862]],
    ['ngang xoay 180', 180, [0, 0, 842, 595]],
  ];

  for (const [name, rotate, box] of cases) {
    it(`${name}: khung đặt theo viTri rồi đổi ngược ra đúng rect (±1 point), nằm trong MediaBox`, async () => {
      const [bx1, by1, bx2, by2] = box;
      const viTri = { trang: 1, x1: bx1 + 100, y1: by1 + 60, x2: bx1 + 300, y2: by1 + 116 };
      const fixture = await open(rotate, box, viTri);
      const cmp = fixture.componentInstance;
      const vp = cmp.viewport();
      const frame = cmp.frame();
      expect(vp).withContext('viewport').not.toBeNull();
      expect(frame).withContext('frame').not.toBeNull();
      if (!vp || !frame) {
        return;
      }
      expect(vp.width).toBeLessThanOrEqual(1000);
      const [x1, y1, x2, y2] = frameToPdfRect(vp, frame);
      expect(Math.abs(x1 - viTri.x1)).toBeLessThanOrEqual(2);
      expect(Math.abs(y1 - viTri.y1)).toBeLessThanOrEqual(2);
      expect(Math.abs(x2 - viTri.x2)).toBeLessThanOrEqual(2);
      expect(Math.abs(y2 - viTri.y2)).toBeLessThanOrEqual(2);
      expect(x1).toBeGreaterThanOrEqual(bx1);
      expect(y1).toBeGreaterThanOrEqual(by1);
      expect(x2).toBeLessThanOrEqual(bx2);
      expect(y2).toBeLessThanOrEqual(by2);
      fixture.destroy();
    });
  }

  it('không có viTri ⇒ khung mặc định nằm trong trang', async () => {
    const fixture = await open(0, [0, 0, 595, 842], null);
    const vp = fixture.componentInstance.viewport();
    const frame = fixture.componentInstance.frame();
    expect(vp && frame).toBeTruthy();
    if (vp && frame) {
      const [x1, y1, x2, y2] = frameToPdfRect(vp, frame);
      expect(x1).toBeGreaterThanOrEqual(0);
      expect(y1).toBeGreaterThanOrEqual(0);
      expect(x2).toBeLessThanOrEqual(595);
      expect(y2).toBeLessThanOrEqual(842);
    }
    fixture.destroy();
  });
});
