import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  EventEmitter,
  inject,
  Input,
  OnChanges,
  Output,
  signal,
  SimpleChanges,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  CmmButtonComponent,
  CmmInputText,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { Observable, tap } from 'rxjs';
import { downloadBpmn, exportXml, getProcessKey, importXml, readFileText } from './bpmn/bpmn-io';
import { DiagramIssue, validateDiagram, validateProcessKey } from './bpmn/diagram-validator';
import { diagramIssuesHtml } from './bpmn/diagram-issues-html';
import { ProcessListService } from '../process-list/services/process-list.service';
import { WfDraftDetail, WfDraftRequest } from '../process-list/dto/process-list.dto';
import { WF_DRAFT_MAX_LENGTH } from '../process-list/constants/process-list.const';
import { XmlPreviewDialogComponent } from './xml-preview-dialog.component';

/**
 * Hành động trên quy trình: lưu, đồng bộ vào engine, xem XML, xuất / nhập file (cục bộ).
 *
 * **Lưu và Đồng bộ là hai việc khác nhau, cố ý tách rời.** `Lưu` ghi bản thiết kế xuống `WF_DRAFT`
 * + MinIO; `Đồng bộ` nạp BPMN vào engine Flowable để runner đọc được cây bước. Người dùng thường
 * sửa nhiều lượt rồi mới muốn áp bản mới cho hồ sơ đang chạy — gộp 2 việc là mỗi lần lưu nháp lại
 * sinh một version definition mới trong engine.
 *
 * Trước khi lưu / đồng bộ, `guardKey` chặn khoá đã thuộc quy trình khác — xem chú thích ở hàm đó.
 */
/**
 * `duplicate: true` cho hộp xác nhận: hộp kiểm tra sơ đồ và hộp "Mã quy trình đã đổi" cùng là
 * `DialogConfirmComponent`, mở nối tiếp (Vẫn lưu nháp → hỏi đổi mã). PrimeNG `DialogService` TỪ CHỐI mở
 * component cùng loại khi hộp trước chưa huỷ xong (còn hiệu ứng đóng) — `open()` trả null, `openDialog`
 * vỡ im lặng: không hộp thoại, không lưu, không báo gì (tester gặp 06/10).
 */
const CONFIRM_CONFIG = { duplicate: true };

@Component({
  selector: 'cdtnn-bpmn-actions',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmInputText],
  templateUrl: './bpmn-actions.component.html',
  styleUrl: './bpmn-actions.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BpmnActionsComponent implements OnChanges {
  @Input({ required: true }) modelerRef!: { current: any };
  /** Tên quy trình — do component cha giữ để prefill khi mở quy trình có sẵn. */
  @Input() name = '';
  /** processKey lúc mở sửa — dùng để cảnh báo khi người dùng đổi process id trong sơ đồ. */
  @Input() originalProcessKey?: string;

  @Output() nameChange = new EventEmitter<string>();
  /** Lưu lần đầu thành công ⇒ cha khoá ô ID của quy trình. */
  @Output() keyOwned = new EventEmitter<string>();

  private readonly service = inject(ProcessListService);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(ToastService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly busy = signal(false);
  /** Khớp `WfDraftServiceImpl.NAME_MAX`: chặn ngay lúc gõ thay vì đợi BE báo lỗi khi Lưu. */
  readonly nameMax = WF_DRAFT_MAX_LENGTH.NAME;

  /**
   * Khoá mà màn này ĐANG SỞ HỮU trong `WF_DRAFT`: lúc sửa = khoá mở ra; lúc tạo mới = rỗng cho tới lần
   * lưu đầu thành công. Thay cho `originalProcessKey` ở mọi chỗ cần biết "khoá này có phải của mình":
   * - Lưu: khoá chưa sở hữu ⇒ `create` (BE kiểm trùng cả bản nháp chưa đồng bộ), đã sở hữu ⇒ upsert.
   *   Trước đây luôn upsert ⇒ tạo mới trùng khoá với bản nháp của người khác là ghi đè im lặng.
   * - Tạo mới → Đồng bộ → Lưu tiếp: khoá đã nằm trong engine nhưng là của chính mình, không báo trùng.
   */
  private ownedKey?: string;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['originalProcessKey']) {
      this.ownedKey = this.originalProcessKey;
    }
  }

  onNameInput(value: string): void {
    this.nameChange.emit(value);
  }

  /** Lưu: sơ đồ có lỗi thì hỏi lại — vẫn cho lưu nháp, vì vẽ dở rồi lưu giữa chừng là chuyện thường. */
  handleSave(): void {
    this.checkDiagram(true, () => this.guardKey(() => this.doSave()));
  }

  /**
   * Đồng bộ: lưu trước, rồi mới nạp vào engine.
   *
   * Deploy KHÔNG tự lưu, nên nếu chỉ deploy thì engine có bản mà `WF_DRAFT` vẫn là bản cũ — mở lại
   * designer sẽ thấy sơ đồ khác với thứ đang chạy. Chuỗi tuần tự (lưu xong mới deploy) tránh đúng
   * chỗ lệch đó; lưu hỏng thì dừng luôn, không deploy.
   */
  handleDeploy(): void {
    this.checkDiagram(false, () => this.guardKey(() => this.doDeploy()));
  }

  /**
   * Kiểm sơ đồ (xem `diagram-validator.ts`). Không lỗi ⇒ chạy `proceed` ngay.
   * Có lỗi ⇒ hiện danh sách: Lưu (`allowAnyway`) được chọn "Vẫn lưu nháp"; Đồng bộ thì CHẶN, vì bản
   * đồng bộ là bản hồ sơ thật sẽ chạy theo.
   */
  private checkDiagram(allowAnyway: boolean, proceed: () => void): void {
    const modeler = this.modelerRef?.current;
    if (!modeler) {
      return;
    }
    // Định dạng mã chỉ kiểm với mã MỚI (tạo mới, hoặc đổi sang mã khác): mã đã lưu từ trước luật
    // 06/10 (vd `Process_NhapLuongThucTrucTiep`) vẫn phải lưu tiếp được.
    const key = getProcessKey(modeler);
    const keyIssue = key === this.ownedKey ? null : validateProcessKey(key);
    const blocking = [...this.panelErrors(), ...(keyIssue ? [keyIssue] : [])];
    const issues = [...blocking, ...validateDiagram(modeler.getDefinitions())];
    if (issues.length === 0) {
      proceed();
      return;
    }
    // Ô panel đang lỗi / mã sai định dạng thì không cho "Vẫn lưu nháp" — phải sửa trước.
    const canSaveAnyway = allowAnyway && blocking.length === 0;
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('workflow.validate.title'),
        description: diagramIssuesHtml(this.translate, issues, this.introKey(allowAnyway, canSaveAnyway)),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: canSaveAnyway ? 'common.cancel' : 'workflow.validate.close',
        btnConfirmLabel: canSaveAnyway ? 'workflow.validate.saveAnyway' : undefined,
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          proceed();
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      }, CONFIRM_CONFIG)
      .subscribe();
  }

  /**
   * Ô đang báo lỗi ở bảng thuộc tính bên phải (bpmn-js). Panel KHÔNG áp giá trị lỗi vào sơ đồ — vd xoá
   * trắng ID thì báo "ID must not be empty." nhưng sơ đồ vẫn giữ mã cũ ⇒ trước đây bấm Lưu vẫn lưu bằng
   * mã cũ và báo thành công, trong khi ô trên màn hình đang trống (DTNN_2026_PM-317). Panel chỉ vẽ phần
   * tử đang chọn nên đọc thẳng DOM là đủ.
   */
  private panelErrors(): DiagramIssue[] {
    const root = this.host.nativeElement.closest('.bpmn-modeler');
    const entries = root ? Array.from(root.querySelectorAll('.bpmn-modeler__panel .bio-properties-panel-entry.has-error')) : [];
    return entries.map((entry) => ({
      key: 'workflow.validate.panelFieldError',
      params: {
        field: (entry.querySelector('label')?.textContent ?? '').trim(),
        error: (entry.querySelector('.bio-properties-panel-error')?.textContent ?? '').trim(),
      },
    }));
  }

  /** Câu mở đầu: Lưu được nháp / Lưu bị chặn (mã sai) / Đồng bộ bị chặn. */
  private introKey(isSave: boolean, canSaveAnyway: boolean): string {
    if (canSaveAnyway) {
      return 'workflow.validate.introSave';
    }
    return isSave ? 'workflow.validate.introSaveBlocked' : 'workflow.validate.introDeploy';
  }

  private async doDeploy(): Promise<void> {
    const modeler = this.modelerRef?.current;
    if (!modeler || this.busy()) {
      return;
    }
    const bpmnXml = await exportXml(modeler);
    const processKey = getProcessKey(modeler);
    const name = this.name || processKey;

    // Khoá sở hữu TRƯỚC lần lưu này: engine dùng nó phân biệt "lên phiên bản" với "tạo quy trình mới".
    const ownedBefore = this.ownedKey;
    this.busy.set(true);
    this.persist({ processKey, name, bpmnXml }).subscribe({
      next: () => {
        this.service.deploy({ processKey, originalKey: ownedBefore }).subscribe({
          next: () => {
            this.busy.set(false);
            this.toast.success(this.translate.instant('workflow.message.deploySuccess', { key: processKey }));
          },
          error: (err) => {
            this.busy.set(false);
            // Đã lưu xong nhưng engine từ chối XML — nói rõ để người dùng biết bản nháp KHÔNG mất.
            this.toast.error(
              err?.error?.error
                || err?.error?.message
                || this.translate.instant('workflow.message.deployFailed'),
            );
          },
        });
      },
      error: (err) => {
        this.busy.set(false);
        this.toast.error(
          err?.error?.error || err?.error?.message || this.translate.instant('common.updateFailed'),
        );
      },
    });
  }

  async handleViewXml(): Promise<void> {
    const modeler = this.modelerRef?.current;
    if (!modeler) {
      return;
    }
    const xml = await exportXml(modeler);
    this.dialogService
      .openDialog(
        XmlPreviewDialogComponent,
        { xml, fileName: this.name || getProcessKey(modeler) },
        { width: '72vw' },
      )
      .subscribe();
  }

  async handleExport(): Promise<void> {
    const modeler = this.modelerRef?.current;
    if (!modeler) {
      return;
    }
    downloadBpmn(await exportXml(modeler), getProcessKey(modeler));
  }

  async handleImportFile(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const modeler = this.modelerRef?.current;
    if (file && modeler) {
      try {
        await importXml(modeler, await readFileText(file));
        this.keepOwnedKey(modeler);
        this.syncNameAfterImport(modeler);
      } catch (err) {
        this.toast.error(`${this.translate.instant('workflow.message.importError')}: ${String(err)}`);
      }
    }
    // Reset để chọn lại đúng file vừa chọn vẫn phát change.
    input.value = '';
  }

  /**
   * Chặn khoá đã thuộc quy trình khác, rồi mới chạy `proceed`.
   *
   * | Chế độ | Khoá | Xử lý |
   * |---|---|---|
   * | Tạo mới (chưa lưu) | đã có chủ | **chặn** |
   * | Tạo mới (chưa lưu) | còn trống | cho qua |
   * | Đã lưu | giữ nguyên (ô ID bị khoá) | cho qua (lên phiên bản) |
   *
   * Từ 06/10 mã KHÔNG sửa được sau khi lưu (ô ID khoá, nhập file thì đặt lại mã — xem
   * `keepOwnedKey`), nên không còn trường hợp "đổi sang khoá khác" và hộp hỏi "tạo quy trình mới".
   *
   * Đây chỉ là lớp báo sớm cho người dùng; `bpm-service` chặn lại lần nữa vì `POST /bpm/deploy`
   * gọi thẳng vẫn tới được.
   */
  private guardKey(proceed: () => void): void {
    const modeler = this.modelerRef?.current;
    const newKey = modeler ? getProcessKey(modeler) : '';
    if (!newKey || newKey === this.ownedKey) {
      proceed();                                    // sửa đúng quy trình của mình
      return;
    }

    this.busy.set(true);
    this.service.definitions().subscribe({
      next: (definitions) => {
        this.busy.set(false);
        const owner = (definitions || []).find((d) => d.key === newKey);
        if (owner) {
          this.toast.error(
            this.translate.instant('workflow.designer.keyTaken', {
              key: newKey,
              name: owner.name || newKey,
              version: owner.version,
            }),
          );
          return;
        }
        proceed();                                  // tạo mới, khoá còn trống
      },
      error: () => {
        this.busy.set(false);
        // Không tra được danh sách thì KHÔNG cho đi tiếp trong im lặng: bỏ qua nghĩa là mất lớp
        // chặn mà người dùng không hay biết. bpm-service vẫn chặn, nhưng ở đây báo sớm và rõ hơn.
        this.toast.error(this.translate.instant('workflow.designer.keyCheckFailed'));
      },
    });
  }

  /**
   * Nhập file vào quy trình đã lưu: file mang `process id` khác thì đặt lại về mã đang mở — mã không
   * sửa được, nhập file chỉ thay NỘI DUNG sơ đồ.
   */
  private keepOwnedKey(modeler: any): void {
    const root = modeler.get('canvas').getRootElement();
    if (this.ownedKey && root?.businessObject?.$type === 'bpmn:Process' && root.id !== this.ownedKey) {
      modeler.get('modeling').updateProperties(root, { id: this.ownedKey });
    }
  }

  /**
   * Nhập file KHÔNG phát `element.changed` cho gốc ⇒ ô Tên quy trình trên toolbar giữ tên cũ (tạo mới: trống)
   * trong khi sơ đồ mang tên của file. Lưu lúc đó ghi `WF_DRAFT.NAME` = tên cũ, hoặc = mã quy trình khi
   * ô trống — danh sách hiện "NHAP_LTM_DCNB" còn màn sửa hiện tên trong XML (tester báo 08/10).
   * File có tên ⇒ toolbar lấy tên file; file không có tên ⇒ giữ tên đang gõ và ghi vào sơ đồ.
   */
  private syncNameAfterImport(modeler: any): void {
    const root = modeler.get('canvas').getRootElement();
    if (root?.businessObject?.$type !== 'bpmn:Process') {
      return;
    }
    const xmlName = (root.businessObject.name ?? '').trim();
    const name = xmlName || this.name;
    if (name) {
      this.nameChange.emit(name);
    }
  }

  /** Lưu theo khoá: chưa sở hữu ⇒ `create` (BE chặn trùng), đã sở hữu ⇒ upsert. Thành công thì nhận khoá. */
  private persist(payload: WfDraftRequest): Observable<WfDraftDetail> {
    const request = payload.processKey === this.ownedKey ? this.service.save(payload) : this.service.create(payload);
    return request.pipe(
      tap(() => {
        if (this.ownedKey !== payload.processKey) {
          this.ownedKey = payload.processKey;
          this.keyOwned.emit(payload.processKey);
        }
      }),
    );
  }

  private async doSave(): Promise<void> {
    const modeler = this.modelerRef?.current;
    if (!modeler || this.busy()) {
      return;
    }
    const bpmnXml = await exportXml(modeler);
    const processKey = getProcessKey(modeler);

    this.busy.set(true);
    this.persist({ processKey, name: this.name || processKey, bpmnXml }).subscribe({
      next: () => {
        this.busy.set(false);
        this.toast.success(this.translate.instant('workflow.message.saveSuccess', { key: processKey }));
      },
      error: (err) => {
        this.busy.set(false);
        this.toast.error(
          err?.error?.error || err?.error?.message || this.translate.instant('common.updateFailed'),
        );
      },
    });
  }
}
