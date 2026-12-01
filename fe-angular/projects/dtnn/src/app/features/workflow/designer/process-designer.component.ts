import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe } from '@ngx-translate/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { BpmnModelerComponent } from './bpmn-modeler.component';

/** 3 chế độ của trang designer. `list` do component cha xử lý, không đến đây. */
export type DesignerMode = 'create' | 'update' | 'detail';

/**
 * Thiết kế quy trình dạng **trang** (không phải dialog): view điều khiển bằng query param
 * `?mode=create|update|detail&id={processKey}`.
 *
 * Bản gốc BCA đổi từ dialog sang trang vì khung 88vw×86vh quá chật cho canvas BPMN + panel thuộc
 * tính + panel cấu hình bước — giữ nguyên quyết định đó.
 */
@Component({
  selector: 'cdtnn-process-designer',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmHeadingDirective, BpmnModelerComponent],
  templateUrl: './process-designer.component.html',
  styleUrl: './process-designer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProcessDesignerComponent {
  @Input({ required: true }) mode!: DesignerMode;
  /** processKey cần xem/sửa; bỏ trống khi mode = create. */
  @Input() processKey?: string;

  @Output() closed = new EventEmitter<void>();

  get titleKey(): string {
    if (this.mode === 'create') {
      return 'workflow.designer.titleCreate';
    }
    return this.mode === 'update' ? 'workflow.designer.titleUpdate' : 'workflow.designer.titleDetail';
  }

  get readOnly(): boolean {
    return this.mode === 'detail';
  }

  handleBack(): void {
    this.closed.emit();
  }
}
