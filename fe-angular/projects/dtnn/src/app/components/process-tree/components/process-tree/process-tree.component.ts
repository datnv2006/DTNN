import { NgClass, NgTemplateOutlet } from '@angular/common';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import {
  afterNextRender,
  afterRenderEffect,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import type { ProcessTreeDirection, ProcessTreeNode } from '../../dto/process-tree.dto';

interface ConnectorLine {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  color: string;
}

interface CircleCenter {
  x: number;
  y: number;
  r: number;
}

const LINE_MAIN = '#cf1322';
const LINE_SOFT = '#f0a8a8';
/** Thân nhánh con lệch về trái mép vòng tròn con — cùng hằng số của prototype. */
const BRANCH_TRUNK_OFFSET = 17;

/** Cây tiến trình nhập/xuất hàng — chỉ hiển thị, mọi quyết định nghiệp vụ do facade xử lý. */
@Component({
  selector: 'cdtnn-process-tree',
  standalone: true,
  imports: [NgClass, NgTemplateOutlet, TranslatePipe, CmmButtonComponent],
  templateUrl: './process-tree.component.html',
  styleUrl: './process-tree.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:click)': 'closeContextMenu()',
    '(document:keydown.escape)': 'closeContextMenu()',
  },
})
export class ProcessTreeComponent {
  readonly nodes = input<ProcessTreeNode[]>([]);
  readonly selectedId = input<string | null>(null);
  /** Nhập vẽ nhánh cấp 1 màu đỏ, xuất vẽ màu hồng và có menu chuột phải — theo 2 runner của prototype. */
  readonly variant = input<ProcessTreeDirection>('import');

  /** Bấm dòng/nhãn node — facade quyết định mở chi tiết, thu/mở nhóm hay mở popup Kết thúc. */
  readonly activate = output<ProcessTreeNode>();
  /** Bấm vòng tròn số của node có nhánh con. */
  readonly nodeToggle = output<ProcessTreeNode>();
  /** Bấm nút "+" hoặc mục "Thêm mới …" của menu chuột phải. */
  readonly add = output<ProcessTreeNode>();

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly list = viewChild.required<ElementRef<HTMLUListElement>>('list');

  readonly lines = signal<ConnectorLine[]>([]);
  readonly svgSize = signal({ width: 0, height: 0 });
  readonly contextMenu = signal<{ x: number; y: number; node: ProcessTreeNode } | null>(null);

  constructor() {
    afterRenderEffect({
      read: () => {
        this.nodes();
        this.variant();
        this.drawConnectors();
      },
    });

    let observer: ResizeObserver | null = null;
    afterNextRender(() => {
      observer = new ResizeObserver(() => this.drawConnectors());
      observer.observe(this.list().nativeElement);
    });
    inject(DestroyRef).onDestroy(() => observer?.disconnect());
  }

  itemClasses(node: ProcessTreeNode): Record<string, boolean> {
    const hasChildren = node.children.length > 0;
    return {
      [`wf-tree-item--level-${node.level}`]: true,
      'is-selected': node.id === this.selectedId(),
      'is-inactive': node.inactive,
      'is-disabled': !(node.navigable || hasChildren),
      'is-tree-group': hasChildren,
      'is-collapsed': hasChildren && node.collapsed,
      'is-doc-filled': node.docGroup && hasChildren,
      'is-empty-doc': node.docGroup && !hasChildren,
    };
  }

  circleClasses(node: ProcessTreeNode): Record<string, boolean> {
    return {
      'wf-tree-circle--sub': node.level > 0,
      [`wf-tree-circle--${node.circle}`]: true,
      'is-toggle': node.children.length > 0,
    };
  }

  isInteractive(node: ProcessTreeNode): boolean {
    return node.navigable || node.children.length > 0;
  }

  handleCircleClick(event: Event, node: ProcessTreeNode): void {
    if (!node.children.length || node.inactive) {
      return;
    }
    event.stopPropagation();
    this.closeContextMenu();
    this.nodeToggle.emit(node);
  }

  handleRowClick(node: ProcessTreeNode): void {
    this.closeContextMenu();
    this.activate.emit(node);
  }

  handleRowKey(event: Event, node: ProcessTreeNode): void {
    event.preventDefault();
    this.activate.emit(node);
  }

  handleAddClick(event: Event, node: ProcessTreeNode): void {
    event.stopPropagation();
    this.closeContextMenu();
    this.add.emit(node);
  }

  handleContextMenu(event: MouseEvent, node: ProcessTreeNode): void {
    if (this.variant() !== 'export' || !node.canAdd || node.inactive) {
      return;
    }
    event.preventDefault();
    const x = Math.max(4, Math.min(event.clientX, window.innerWidth - 188));
    const y = Math.max(4, Math.min(event.clientY, window.innerHeight - 48));
    this.contextMenu.set({ x, y, node });
  }

  closeContextMenu(): void {
    if (this.contextMenu()) {
      this.contextMenu.set(null);
    }
  }

  /** Vẽ lại đường nối theo vị trí thật của vòng tròn (nhãn xuống dòng vẫn nối đúng). */
  private drawConnectors(): void {
    const hostEl = this.host.nativeElement;
    const listEl = this.list().nativeElement;
    const base = hostEl.getBoundingClientRect();
    const armColor = this.variant() === 'import' ? LINE_MAIN : LINE_SOFT;
    const lines: ConnectorLine[] = [];

    const push = (x1: number, y1: number, x2: number, y2: number, color: string): void => {
      lines.push({ x1: Math.round(x1), y1: Math.round(y1), x2: Math.round(x2), y2: Math.round(y2), color });
    };
    const centerOf = (li: Element): CircleCenter | null => {
      const circle = li.querySelector(':scope > .wf-tree-row .wf-tree-circle');
      if (!circle) {
        return null;
      }
      const r = circle.getBoundingClientRect();
      return { x: r.left + r.width / 2 - base.left, y: r.top + r.height / 2 - base.top, r: r.width / 2 };
    };
    const itemsOf = (ul: Element): Element[] =>
      Array.from(ul.children).filter((el) => el.classList.contains('wf-tree-item'));

    const drawBranch = (li: Element, depth: number): void => {
      const ul = li.querySelector(':scope > .wf-tree-children');
      const parent = centerOf(li);
      if (!(ul && parent)) {
        return;
      }
      const kids = itemsOf(ul)
        .map((el) => ({ el, c: centerOf(el) }))
        .filter((k): k is { el: Element; c: CircleCenter } => k.c !== null);
      if (!kids.length) {
        return;
      }
      const first = kids[0].c;
      const last = (kids.at(-1) ?? kids[0]).c;
      const isRoot = depth === 0;
      const trunkX = isRoot ? parent.x : first.x - first.r - BRANCH_TRUNK_OFFSET;
      const arm = isRoot ? armColor : LINE_SOFT;
      if (!isRoot) {
        push(parent.x, parent.y, trunkX, parent.y, arm);
      }
      push(trunkX, parent.y, trunkX, last.y, isRoot ? LINE_MAIN : LINE_SOFT);
      for (const kid of kids) {
        push(trunkX, kid.c.y, kid.c.x - kid.c.r, kid.c.y, arm);
        drawBranch(kid.el, depth + 1);
      }
    };

    const roots = itemsOf(listEl);
    for (let i = 0; i < roots.length - 1; i++) {
      const a = centerOf(roots[i]);
      const b = centerOf(roots[i + 1]);
      if (a && b) {
        push(a.x, a.y, a.x, b.y, LINE_MAIN);
      }
    }
    for (const root of roots) {
      drawBranch(root, 0);
    }

    this.lines.set(lines);
    this.svgSize.set({ width: hostEl.scrollWidth, height: hostEl.scrollHeight });
  }
}
