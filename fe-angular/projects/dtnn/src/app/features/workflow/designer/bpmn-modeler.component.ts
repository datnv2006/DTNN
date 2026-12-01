import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  Input,
  OnChanges,
  OnDestroy,
  OnInit,
  signal,
  SimpleChanges,
  ViewChild,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslateService } from '@ngx-translate/core';
import BpmnModeler from 'bpmn-js/lib/Modeler';
import { is } from 'bpmn-js/lib/util/ModelUtil';
import { BpmnPropertiesPanelModule, BpmnPropertiesProviderModule } from 'bpmn-js-properties-panel';
import { ToastService } from '@cdtnn-core/ui';
import FlowablePropertiesProviderModule from './bpmn/flowable-properties-provider';
import FlowableModdle from './bpmn/flowable-moddle.json';
import { emptyDiagram, newProcessKey } from './bpmn/empty-diagram';
import { importXml } from './bpmn/bpmn-io';
import { setDesignerTranslate } from './bpmn/designer-i18n';
import { ProcessListService } from '../process-list/services/process-list.service';
import { BpmnActionsComponent } from './bpmn-actions.component';
import { BpmnToolbarComponent } from './bpmn-toolbar.component';
import { TaskConfigPanelComponent } from './task-config-panel.component';

/**
 * Modeler BPMN kéo-thả + panel thuộc tính Flowable.
 *
 * - Chọn ServiceTask → panel bên phải cho cấu hình Implementation = Delegate Expression (`${bean}`).
 * - `readOnly`: ẩn hành động ghi (Lưu / Nhập file), ẩn palette + context-pad; vẫn xem cấu hình + zoom.
 *
 * Nút "Đồng bộ" (nạp vào Flowable) nằm ở `BpmnActionsComponent`, đi qua `POST /wf-draft/deploy`.
 */
@Component({
  selector: 'cdtnn-bpmn-modeler',
  standalone: true,
  imports: [CommonModule, BpmnActionsComponent, BpmnToolbarComponent, TaskConfigPanelComponent],
  templateUrl: './bpmn-modeler.component.html',
  styleUrl: './bpmn-modeler.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BpmnModelerComponent implements OnInit, OnChanges, OnDestroy {
  /** processKey của quy trình cần mở sửa/xem; bỏ trống = tạo mới (diagram trống). */
  @Input() processKey?: string;
  /** Chế độ chỉ-đọc (thao tác Xem). */
  @Input() readOnly = false;

  @ViewChild('canvas', { static: true }) canvasRef!: ElementRef<HTMLDivElement>;
  @ViewChild('panel', { static: true }) panelRef!: ElementRef<HTMLDivElement>;

  private readonly translate = inject(TranslateService);
  private readonly toast = inject(ToastService);
  private readonly service = inject(ProcessListService);

  /** Tên quy trình — prefill ô input, đồng bộ khi mở quy trình có sẵn. */
  readonly name = signal('');
  /**
   * Mã quy trình đã lưu — có giá trị thì ô ID của quy trình bị khoá.
   * Sửa: = mã mở ra. Tạo mới: rỗng tới lần Lưu đầu thành công (`onKeyOwned`).
   */
  private ownedKey: string | undefined;

  /** Phần tử đang chọn trên sơ đồ — nuôi panel "Cấu hình bước" ở đáy. */
  readonly selected = signal<any>(null);

  private modeler: any = null;
  private detachEvents: (() => void) | null = null;

  ngOnInit(): void {
    // Nạp TranslateService cho phần preact của properties-panel (xem designer-i18n.ts).
    setDesignerTranslate(this.translate);
    this.createModeler();
    this.loadDraft();
  }

  ngOnChanges(changes: SimpleChanges): void {
    // Đổi quy trình hoặc đổi chế độ → dựng lại modeler, tránh dùng lại canvas cũ.
    // Bản gốc React làm bằng `key={...}` để remount; Angular phải tự huỷ và tạo lại.
    if ((changes['processKey'] && !changes['processKey'].firstChange)
      || (changes['readOnly'] && !changes['readOnly'].firstChange)) {
      this.destroyModeler();
      this.createModeler();
      this.loadDraft();
    }
  }

  ngOnDestroy(): void {
    this.destroyModeler();
  }

  /** Ref dạng object để truyền xuống các component con (giống `modelerRef` của bản gốc). */
  get modelerRef(): { current: any } {
    return { current: this.modeler };
  }

  /**
   * Ô "Tên quy trình" trên toolbar và General → Name là CÙNG MỘT tên: toolbar ghi `WF_DRAFT.NAME` khi Lưu,
   * còn `name` của `<bpmn:process>` là tên Flowable dùng sau khi Đồng bộ. Trước đây 2 nơi rời nhau ⇒ gõ
   * tên ở toolbar thì panel trống và quy trình vào engine không có tên. Gõ ở đây ⇒ ghi luôn vào XML;
   * chiều ngược lại xem `onElementChanged` trong {@link bindSelectionEvents}.
   */
  onNameChange(value: string): void {
    this.name.set(value);
    this.writeProcessName(value);
  }

  /** Phần tử gốc nếu là `bpmn:Process` (sơ đồ có Pool thì gốc là collaboration ⇒ bỏ qua). */
  private processRoot(): any {
    const root = this.modeler?.get('canvas').getRootElement();
    return root && is(root, 'bpmn:Process') ? root : null;
  }

  /** Ghi tên vào `<bpmn:process name>` qua modeling (có undo, panel tự vẽ lại). Trùng thì bỏ qua. */
  private writeProcessName(value: string): void {
    const root = this.processRoot();
    if (!root || (root.businessObject.name ?? '') === value) {
      return;
    }
    this.modeler.get('modeling').updateProperties(root, { name: value || undefined });
  }

  /** Lần Lưu đầu của quy trình tạo mới xong ⇒ khoá ô ID, vẽ lại panel nếu đang hiện quy trình. */
  onKeyOwned(key: string): void {
    this.ownedKey = key;
    const root = this.modeler?.get('canvas').getRootElement();
    if (root) {
      this.modeler.get('eventBus').fire('elements.changed', { elements: [root] });
    }
  }

  private createModeler(): void {
    this.ownedKey = this.processKey;
    this.modeler = new BpmnModeler({
      wfKeyLock: { isLocked: () => !!this.ownedKey },
      container: this.canvasRef.nativeElement,
      propertiesPanel: { parent: this.panelRef.nativeElement },
      additionalModules: [
        BpmnPropertiesPanelModule,
        BpmnPropertiesProviderModule,
        FlowablePropertiesProviderModule,
      ],
      moddleExtensions: { flowable: FlowableModdle },
    });

    this.modeler
      // Tạo mới: sinh mã riêng ngay khi mở (xem newProcessKey). Sửa/xem: sơ đồ thật nạp đè ở loadDraft().
      .importXML(emptyDiagram(newProcessKey()))
      .then(() => this.modeler.get('canvas').zoom('fit-viewport', 'auto'))
      .catch((err: unknown) => console.error('[bpmn] importXML thất bại', err));

    this.bindSelectionEvents();
  }

  /**
   * Bám sự kiện chọn của bpmn-js.
   * `element.changed` là BẮT BUỘC bên cạnh `selection.changed`: sửa thuộc tính không phát
   * `selection.changed`, thiếu nó thì panel giữ dữ liệu cũ sau undo/redo.
   */
  private bindSelectionEvents(): void {
    const eventBus = this.modeler.get('eventBus');
    const onSelectionChanged = (e: any) => this.selected.set(e?.newSelection?.[0] ?? null);
    const onElementChanged = (e: any) => {
      const cur = this.selected();
      if (cur && e?.element?.id === cur.id) {
        this.selected.set(e.element);
      }
      // Sửa General → Name của quy trình (hoặc undo/redo) ⇒ ô Tên quy trình trên toolbar theo.
      const root = this.processRoot();
      if (root && e?.element === root) {
        const xmlName = root.businessObject.name ?? '';
        if (xmlName !== this.name()) {
          this.name.set(xmlName);
        }
      }
    };
    eventBus.on('selection.changed', onSelectionChanged);
    eventBus.on('element.changed', onElementChanged);
    this.detachEvents = () => {
      eventBus.off('selection.changed', onSelectionChanged);
      eventBus.off('element.changed', onElementChanged);
    };
  }

  /** Nạp quy trình cần sửa/xem. Tạo mới thì giữ diagram trống đã import ở createModeler(). */
  private loadDraft(): void {
    if (!this.processKey) {
      this.name.set('');
      return;
    }
    const key = this.processKey;
    this.service.getByProcessKey(key).subscribe({
      next: (draft) => {
        // Modeler có thể đã bị huỷ/dựng lại trong lúc chờ response.
        if (!this.modeler || this.processKey !== key || !draft?.bpmnXml) {
          return;
        }
        importXml(this.modeler, draft.bpmnXml)
          .then(() => {
            // Tên trong XML thắng: đó là tên engine dùng, và quy trình seed có XML cụ thể hơn DB
            // (vd "Xuất lương thực, muối — Tiêu hủy" vs "Xuất lương thực, muối"). Lần Lưu sau DB khớp theo.
            // XML trống (bản lưu trước khi sửa lỗi) ⇒ lấy tên DB điền vào XML.
            const xmlName = this.processRoot()?.businessObject.name ?? '';
            this.name.set(xmlName || draft.name || key);
            if (!xmlName && draft.name && !this.readOnly) {
              this.writeProcessName(draft.name);
            }
          })
          .catch((err: unknown) =>
            this.toast.error(`${this.translate.instant('workflow.message.loadError')}: ${String(err)}`),
          );
      },
      error: () => this.toast.error(this.translate.instant('workflow.message.loadError')),
    });
  }

  private destroyModeler(): void {
    this.detachEvents?.();
    this.detachEvents = null;
    this.selected.set(null);
    if (this.modeler) {
      this.modeler.destroy();
      this.modeler = null;
    }
  }
}
