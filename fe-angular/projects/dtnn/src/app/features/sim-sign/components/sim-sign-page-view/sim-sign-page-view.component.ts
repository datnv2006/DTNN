import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type ElementRef,
  effect,
  inject,
  input,
  model,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import type { PDFDocumentProxy, RenderTask } from 'pdfjs-dist';
import type { SignatureTemplate, SignFrame, SimSignDocument } from '../../dto/sim-sign.dto';
import { openPdf } from '../../utils/pdfjs-loader';
import {
  clampFrame,
  defaultFrame,
  frameForTemplate,
  frameFromPdfRect,
  moveFrame,
  type ResizeHandle,
  resizeFrame,
  type ViewportLike,
} from '../../utils/sim-sign-geometry';

/** Chiều rộng tối đa của trang hiển thị (ĐT §9.1). */
const MAX_PAGE_WIDTH = 1000;

export interface PageViewTemplate {
  template: SignatureTemplate;
  /** Cỡ ảnh (px) — dùng khi mẫu để trống width/height. */
  natural: { width: number; height: number } | null;
  /** `blob:` URL ảnh xem trước trong khung. */
  url: string;
}

type DragMode = ResizeHandle | 'move';

/**
 * Một trang PDF (pdf.js, vừa chiều rộng tối đa 1000 px) + khung chữ ký kéo thả / đổi cỡ ở góc trên trái và dưới
 * phải, giữ tỉ lệ, rộng ≥ 80 px, không ra ngoài trang (ĐT §9.1). Toạ độ khung là px trên viewport đang hiển thị;
 * đổi sang point PDF bằng `viewport().convertToPdfPoint` (ĐT §10) ở `frameToPdfRect`.
 */
@Component({
  selector: 'dtnn-sim-sign-page-view',
  standalone: true,
  templateUrl: './sim-sign-page-view.component.html',
  styleUrl: './sim-sign-page-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimSignPageViewComponent {
  readonly pdf = input.required<Uint8Array<ArrayBuffer>>();
  readonly page = input.required<number>();
  /** Vị trí đề xuất từ BE (`viTri`) — chỉ dùng để đặt khung lần đầu. */
  readonly suggested = input<SimSignDocument['viTri']>(null);
  readonly selected = input<PageViewTemplate | null>(null);
  readonly frame = model<SignFrame | null>(null);

  readonly pageCount = output<number>();
  readonly pageChange = output<number>();
  readonly loadFailed = output<string>();

  readonly viewport = signal<ViewportLike | null>(null);
  readonly rendering = signal(true);

  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly wrap = viewChild.required<ElementRef<HTMLElement>>('wrap');
  private doc: PDFDocumentProxy | null = null;
  private task: RenderTask | null = null;
  private seq = 0;
  private placed = false;
  private appliedTemplate: PageViewTemplate | null = null;
  private drag: { mode: DragMode; startX: number; startY: number; origin: SignFrame } | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.seq++;
      this.task?.cancel();
      void this.doc?.loadingTask.destroy();
    });
    effect(() => {
      const bytes = this.pdf();
      untracked(() => void this.load(bytes));
    });
    effect(() => {
      const n = this.page();
      untracked(() => void this.render(n));
    });
    // Đổi mẫu (hoặc mẫu tải xong sau PDF) ⇒ khung theo cỡ mẫu. Chỉ một lần cho mỗi lần chọn: đổi trang không được
    // đặt lại cỡ mà người dùng đã kéo.
    effect(() => {
      const sel = this.selected();
      const vp = this.viewport();
      if (sel && vp && sel !== this.appliedTemplate) {
        this.appliedTemplate = sel;
        untracked(() =>
          this.frame.set(frameForTemplate(vp, sel.template, this.frame() ?? defaultFrame(vp), sel.natural)),
        );
      }
    });
  }

  private async load(bytes: Uint8Array<ArrayBuffer>): Promise<void> {
    const seq = ++this.seq;
    this.rendering.set(true);
    try {
      const doc = await openPdf(bytes);
      if (seq !== this.seq) {
        void doc.loadingTask.destroy();
        return;
      }
      void this.doc?.loadingTask.destroy();
      this.doc = doc;
      this.placed = false;
      this.pageCount.emit(doc.numPages);
      const start = this.suggested()?.trang ?? 1;
      const first = Math.min(Math.max(start, 1), doc.numPages);
      if (first !== this.page()) {
        this.pageChange.emit(first);
      } else {
        await this.render(first);
      }
    } catch {
      this.rendering.set(false);
      this.loadFailed.emit('Không hiển thị được tài liệu PDF.');
    }
  }

  private async render(pageNumber: number): Promise<void> {
    const doc = this.doc;
    if (!doc || pageNumber < 1 || pageNumber > doc.numPages) {
      return;
    }
    const seq = ++this.seq;
    this.rendering.set(true);
    try {
      this.task?.cancel();
      const page = await doc.getPage(pageNumber);
      const base = page.getViewport({ scale: 1 });
      const room = Math.min(this.wrap().nativeElement.clientWidth || MAX_PAGE_WIDTH, MAX_PAGE_WIDTH);
      const vp = page.getViewport({ scale: room / base.width });
      const dpr = window.devicePixelRatio || 1;
      const canvas = this.canvas().nativeElement;
      canvas.width = Math.floor(vp.width * dpr);
      canvas.height = Math.floor(vp.height * dpr);
      canvas.style.width = `${vp.width}px`;
      canvas.style.height = `${vp.height}px`;
      this.task = page.render({ canvas, viewport: vp, transform: dpr === 1 ? undefined : [dpr, 0, 0, dpr, 0, 0] });
      await this.task.promise;
      if (seq !== this.seq) {
        return;
      }
      this.adoptViewport(vp);
      this.rendering.set(false);
    } catch (e) {
      if ((e as { name?: string })?.name === 'RenderingCancelledException') {
        return;
      }
      this.rendering.set(false);
      this.loadFailed.emit('Không hiển thị được tài liệu PDF.');
    }
  }

  /** Viewport mới: đặt khung lần đầu theo `viTri`; các lần sau co giãn theo tỉ lệ trang rồi kẹp vào trong trang. */
  private adoptViewport(vp: ViewportLike): void {
    const old = this.viewport();
    this.viewport.set(vp);
    const current = this.frame();
    if (!this.placed) {
      const s = this.suggested();
      this.frame.set(s && s.trang === this.page() ? frameFromPdfRect(vp, s.x1, s.y1, s.x2, s.y2) : defaultFrame(vp));
      this.placed = true;
    } else if (current) {
      const k = old ? vp.scale / old.scale : 1;
      this.frame.set(clampFrame(vp, { x: current.x * k, y: current.y * k, w: current.w * k, h: current.h * k }));
    }
  }

  startDrag(event: PointerEvent, mode: DragMode): void {
    const f = this.frame();
    if (!f) {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    (event.target as Element).setPointerCapture?.(event.pointerId);
    this.drag = { mode, startX: event.clientX, startY: event.clientY, origin: f };
  }

  onDrag(event: PointerEvent): void {
    const d = this.drag;
    const vp = this.viewport();
    if (!d || !vp) {
      return;
    }
    const dx = event.clientX - d.startX;
    const dy = event.clientY - d.startY;
    this.frame.set(d.mode === 'move' ? moveFrame(vp, d.origin, dx, dy) : resizeFrame(vp, d.origin, d.mode, dx));
  }

  endDrag(): void {
    this.drag = null;
  }
}
