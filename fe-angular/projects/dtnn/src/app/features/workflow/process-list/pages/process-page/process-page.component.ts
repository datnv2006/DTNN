import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { ProcessListFacade } from '../../process-list.facade';
import { ProcessViewMode } from '../../dto/process-list.dto';
import { ProcessListComponent } from '../process-list/process-list.component';
// `import type` cho DesignerMode: trộn type + component trong CÙNG một câu import làm Angular
// không rewrite được import của component thành dynamic import, và `@defer` mất tác dụng tách chunk
// (bpmn-js ~1.7MB bị nhồi vào chunk của trang danh sách). Đã kiểm bằng kích thước chunk.
import type { DesignerMode } from '../../../designer/process-designer.component';
import { ProcessDesignerComponent } from '../../../designer/process-designer.component';

/**
 * Điểm vào của chức năng "Thiết kế quy trình": chọn giữa bảng danh sách và trang designer theo
 * query param `?mode=create|update|detail&id={processKey}`.
 *
 * Vì sao dùng query param chứ không phải route con: F5 / chia sẻ link vẫn ở đúng quy trình, và bấm
 * lại menu (về base URL, mất query param) tự quay về danh sách — giống bản gốc BCA.
 * Giá trị `mode` lạ trên URL → coi như danh sách, không báo lỗi.
 */
@Component({
  selector: 'cdtnn-process-page',
  standalone: true,
  imports: [CommonModule, ProcessListComponent, ProcessDesignerComponent],
  templateUrl: './process-page.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProcessPageComponent {
  readonly facade = inject(ProcessListFacade);
  private readonly route = inject(ActivatedRoute);

  private readonly params = toSignal(this.route.queryParamMap, { requireSync: true });

  readonly view = computed<ProcessViewMode>(() => {
    const mode = this.params().get('mode');
    return mode === 'create' || mode === 'update' || mode === 'detail' ? mode : 'list';
  });

  readonly processKey = computed<string | undefined>(() => this.params().get('id') ?? undefined);

  /** Ép kiểu an toàn: template chỉ render designer khi view !== 'list'. */
  readonly designerMode = computed<DesignerMode>(() => this.view() as DesignerMode);

  constructor() {
    // Reset state khi rời HẲN màn — đặt ở đây chứ không ở ProcessListComponent, vì danh sách bị huỷ
    // mỗi lần mở designer mà state phân trang + dòng chọn phải còn khi Quay lại.
    inject(DestroyRef).onDestroy(() => this.facade.destroy());
  }

  handleClose(): void {
    this.facade.backToList();
  }
}
