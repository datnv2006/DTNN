import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  Input,
  OnChanges,
  SimpleChanges,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { is } from 'bpmn-js/lib/util/ModelUtil';
import { debounceTime, map } from 'rxjs';

import { CmmSelectComponent, CmmTextDirective, CmmInputText } from '@cdtnn-core/ui';

import { DocTypeOption } from '../process-list/dto/process-list.dto';
import { ProcessListService } from '../process-list/services/process-list.service';
import { WarehouseService } from '../../category/warehouse/services/warehouse.service';
import type { WarehouseTreeNode } from '../../quality/shared/services/quality-option.service';
import { ApDomainService } from '../../category/ap-domain/services/ap-domain.service';
import { SIGN_ROLE_DOMAIN_TYPE, signRoleCatalog, signRoleOptions } from './bpmn/sign-role-catalog';
import { loadConditionVarCatalog } from './bpmn/condition-variables';
import { WarehouseSignRoleRow } from './bpmn/sign-role-by-warehouse';
import { WarehouseSignRoleTableComponent } from './warehouse-sign-role-table.component';

import {
  DurationUnit,
  SCOPE_LEVEL_OPTIONS,
  StepConfig,
  readStepConfig,
  splitDuration,
  toDueHours,
  writeStepConfig,
} from './bpmn/step-config';

/**
 * Panel đáy — khai **cấu hình bước** cho phần tử đang chọn, ghi thẳng vào `flowable:properties`
 * trong BPMN XML (xem `step-config.ts`) nên cấu hình đi theo đúng bản quy trình đã lưu.
 *
 * Hai nhóm:
 * - **Ai thực hiện** (`bpmn:UserTask`): vai trò ký × cấp đơn vị + hạn xử lý.
 * - **Bước nghiệp vụ** (`UserTask` và `SubProcess`): chỉ **Loại chứng từ** + **Nhãn trên cây** — 2 field
 *   mà runtime (`document-dynamic/menu-process-context.util.ts`) thật sự đọc.
 *
 * Các field khác của `StepConfig` (screenRef / docTable / codeField / subTabId / columnSet / icon /
 * repeatSource) là di sản của runner React, fe-angular không đọc ⇒ KHÔNG có ô nhập, nhưng giá trị đã có
 * trong XML được GIỮ NGUYÊN khi lưu (xem {@link buildConfig}).
 *
 * ⚠️ **Khác bản gốc BCA:** bản gốc khai người thực hiện bằng id (`candidateUsers` /
 * `positionIds` / `departmentIds`) với dropdown tìm kiếm phía server. DTNN **chưa có Keycloak và
 * chưa có phân hệ người dùng**, mà id chức danh của bản gốc lại gắn theo từng đơn vị nên dùng chung
 * một quy trình cho nhiều chi cục là bùng nổ tổ hợp. Ở đây khai **vai trò × cấp đơn vị**; đơn vị cụ
 * thể do `bpm-service` suy lúc chạy từ cây kho của chính chứng từ. Nhờ vậy màn này dùng được ngay,
 * không chờ phân hệ người dùng.
 *
 * Property lạ trong XML (vd `positionIds` của file nhập từ hệ thống khác) được **giữ nguyên** khi
 * lưu — xem `StepConfig.unknown`.
 */
@Component({
  selector: 'cdtnn-task-config-panel',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmSelectComponent,
    CmmTextDirective,
    CmmInputText,
    WarehouseSignRoleTableComponent,
  ],
  templateUrl: './task-config-panel.component.html',
  styleUrl: './task-config-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TaskConfigPanelComponent implements OnChanges {
  /** Ref tới BpmnModeler — cần `modeling` + `bpmnFactory` để ghi ngược vào XML. */
  @Input({ required: true }) modelerRef!: { current: any };
  /** Phần tử đang chọn trên sơ đồ. */
  @Input() element: any = null;
  /** Chế độ Xem — khoá mọi ô nhập. */
  @Input() readOnly = false;

  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly processService = inject(ProcessListService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly warehouseService = inject(WarehouseService);

  /** `bpmn:UserTask` — hiện cả 2 nhóm. */
  readonly isUserTask = signal(false);
  /** `bpmn:SubProcess` — chỉ hiện nhóm bước nghiệp vụ (nhóm gom, không ai "thực hiện"). */
  readonly isGroup = signal(false);
  readonly isEditable = computed(() => this.isUserTask() || this.isGroup());
  readonly stepLabel = signal('');

  /** Dòng "Vai ký riêng theo kho" của bước đang chọn (ghi vào XML mỗi lần đổi, không qua debounce của form). */
  readonly warehouseRows = signal<WarehouseSignRoleRow[]>([]);
  /** Cây kho cho ô chọn kho; lỗi tải ⇒ rỗng (bảng vẫn hiện id, không chặn thao tác khác). */
  readonly warehouseTree = signal<WarehouseTreeNode[]>([]);

  /** Property lạ đọc được từ XML của bước đang chọn — ghi lại nguyên vẹn, không để mất. */
  private unknownProps: Record<string, string> = {};

  readonly form = this.fb.group({
    signRole: [''],
    scopeLevel: [''],
    dueValue: [''],
    dueUnit: ['HOUR' as DurationUnit],

    docType: [''],
    treeLabel: [''],
  });

  /** Danh mục `DOC_TYPE` còn hiệu lực — nạp 1 lần khi mở designer. */
  private readonly docTypes = signal<DocTypeOption[]>([]);
  /** Loại chứng từ đang lưu trong XML của phần tử đang chọn — để hiện được cả mã không có trong danh mục. */
  private readonly savedDocType = signal('');
  /** Vai ký đang lưu trong XML của phần tử đang chọn — hiện được cả mã đã bị gỡ khỏi danh mục. */
  private readonly savedSignRole = signal('');

  readonly unitOptions = computed(() => [
    { value: 'HOUR', label: this.translate.instant('workflow.taskConfig.unitHour') },
    { value: 'DAY', label: this.translate.instant('workflow.taskConfig.unitDay') },
  ]);

  /** Option có thêm mục rỗng ở đầu = "không ràng buộc" (khác với "chưa chọn"). */
  /**
   * Vai ký lấy từ AP_DOMAIN `SIGN_ROLE` (xem `sign-role-catalog.ts`). Mã đã khai trong XML mà danh mục không
   * còn vẫn được thêm cuối danh sách — không thì ô hiện trống và người dùng tưởng chưa khai.
   */
  readonly signRoleOptions = computed(() => {
    const options = [
      { value: '', label: this.translate.instant('workflow.taskConfig.noConstraint') },
      ...signRoleOptions(),
    ];
    const saved = this.savedSignRole();
    if (saved && !options.some((o) => o.value === saved)) {
      options.push({ value: saved, label: this.translate.instant('workflow.taskConfig.notInCatalog', { code: saved }) });
    }
    return options;
  });
  /** Vai ký của bảng theo kho: BẮT BUỘC chọn nên bỏ mục rỗng; mã đang khai mà danh mục không còn vẫn giữ lại. */
  readonly warehouseRoleOptions = computed(() => {
    const options = this.signRoleOptions().filter((o) => o.value !== '');
    for (const row of this.warehouseRows()) {
      if (row.signRole && !options.some((o) => o.value === row.signRole)) {
        options.push({ value: row.signRole, label: this.translate.instant('workflow.taskConfig.notInCatalog', { code: row.signRole }) });
      }
    }
    return options;
  });
  /** Bỏ trống cấp = đơn vị GẦN NHẤT (từ kho của chứng từ trở lên) có người giữ vai — xem `WfUserRoleServiceImpl.resolveNearest`. */
  readonly scopeLevelOptions = computed(() => this.withBlank(SCOPE_LEVEL_OPTIONS, 'workflow.taskConfig.nearestUnit'));

  /**
   * Ô chọn Loại chứng từ: "mã — tên" lấy từ danh mục.
   * Mã đã khai trong XML mà danh mục không có (2 hệ mã DOC_TYPE song song, hoặc loại đã hết hiệu lực)
   * vẫn được thêm vào cuối danh sách — không thì ô hiện trống và người dùng tưởng chưa khai.
   */
  readonly docTypeOptions = computed(() => {
    const options = [
      { value: '', label: this.translate.instant('workflow.taskConfig.noConstraint') },
      ...this.docTypes().map((d) => ({ value: d.code, label: `${d.code} — ${d.name}` })),
    ];
    const saved = this.savedDocType();
    if (saved && !options.some((o) => o.value === saved)) {
      options.push({ value: saved, label: this.translate.instant('workflow.taskConfig.docTypeNotInCatalog', { code: saved }) });
    }
    return options;
  });

  constructor() {
    /*
     * Ghi vào XML sau mỗi thay đổi. debounce 300ms vì có ô nhập text/số — commit từng ký tự sẽ sinh
     * hàng loạt updateModdleProperties, làm command stack của bpmn-js đầy bước undo vô nghĩa.
     *
     * `map` CHỐT element + giá trị NGAY LÚC PHÁT, trước khi debounce đếm. Thiếu bước này thì sửa
     * bước A rồi click sang bước B trong vòng 300ms sẽ ghi giá trị của B vào A (lúc commit chạy thì
     * `this.element` và form đã là của B).
     */
    this.form.valueChanges
      .pipe(
        map(() => ({ element: this.element, value: this.form.getRawValue(), rows: this.warehouseRows() })),
        debounceTime(300),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(({ element, value, rows }) => this.commit(element, value, rows));

    this.warehouseService
      .getTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (tree) => this.warehouseTree.set((tree ?? []) as WarehouseTreeNode[]),
        error: () => this.warehouseTree.set([]),
      });

    // Lỗi / chưa seed AP_DOMAIN: signRoleCatalog rỗng ⇒ dùng danh sách cứng dự phòng.
    this.apDomainService
      .getByTypeActive(SIGN_ROLE_DOMAIN_TYPE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => signRoleCatalog.set((rows ?? []).map((r) => ({ value: r.code, label: r.name }))),
        error: () => signRoleCatalog.set([]),
      });
    // Biến điều kiện mũi tên cho bộ kiểm sơ đồ (AP_DOMAIN WF_CONDITION_VAR); lỗi ⇒ bản dự phòng.
    loadConditionVarCatalog(this.apDomainService).pipe(takeUntilDestroyed(this.destroyRef)).subscribe();

    // Lỗi tải danh mục: ô chọn chỉ còn "Không ràng buộc" + mã đang khai; không chặn thao tác khác.
    this.processService
      .docTypes()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.docTypes.set(list), error: () => this.docTypes.set([]) });
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['element'] || changes['readOnly']) {
      this.reload();
    }
  }

  /** Nạp lại cấu hình đã lưu trong XML của chính phần tử đang chọn. */
  private reload(): void {
    const userTask = !!this.element && is(this.element, 'bpmn:UserTask');
    const group = !!this.element && is(this.element, 'bpmn:SubProcess');
    this.isUserTask.set(userTask);
    this.isGroup.set(group);

    if (!(userTask || group)) {
      this.stepLabel.set('');
      this.unknownProps = {};
      this.savedDocType.set('');
      this.savedSignRole.set('');
      this.warehouseRows.set([]);
      this.setFormQuietly(null);
      return;
    }

    this.stepLabel.set(this.element.businessObject?.name || this.element.id);
    const saved = readStepConfig(this.element);
    this.unknownProps = saved.unknown;
    this.savedDocType.set(saved.docType);
    this.savedSignRole.set(saved.signRole);
    this.warehouseRows.set(saved.signRoleByWarehouse);
    this.setFormQuietly(saved);
  }

  /**
   * Đặt giá trị form mà KHÔNG kích hoạt ghi ngược vào XML.
   * `emitEvent: false` là điều kiện đủ — nạp lại form khi đổi bước không phát `valueChanges`, nên
   * không có lượt commit oan nào làm sơ đồ bị đánh dấu đã-sửa.
   */
  /**
   * Rời ô Hạn xử lý: ghi ngay (không đợi debounce) rồi hiện lại ĐÚNG giá trị đã lưu trong XML — hạn lưu
   * theo giờ NGUYÊN (`toDueHours` làm tròn).
   * Trước đây dán/gõ số lẻ (1.7) thì XML lưu 2 giờ — panel bên phải hiện "2 Giờ" — mà ô này vẫn "1.7"
   * tới khi F5. Không đồng bộ ngay lúc gõ: đang gõ "1." mà ép về "1" là mất ký tự người dùng đang nhập.
   */
  onDueBlur(): void {
    if (this.readOnly || !this.element) {
      return;
    }
    this.commit(this.element, this.form.getRawValue(), this.warehouseRows());
    const duration = splitDuration(readStepConfig(this.element).dueHours);
    this.form.patchValue({ dueValue: duration.value, dueUnit: duration.unit }, { emitEvent: false });
  }

  private setFormQuietly(saved: StepConfig | null): void {
    const duration = splitDuration(saved?.dueHours ?? null);
    this.form.reset(
      {
        signRole: saved?.signRole ?? '',
        scopeLevel: saved?.scopeLevel ?? '',
        dueValue: duration.value,
        dueUnit: duration.unit,
        docType: saved?.docType ?? '',
        treeLabel: saved?.treeLabel ?? '',
      },
      { emitEvent: false },
    );
  }

  /** Bảng theo kho đổi dòng: ghi ngay vào XML (thao tác rời rạc — thêm/xoá/chọn — không cần debounce). */
  onWarehouseRowsChange(rows: WarehouseSignRoleRow[]): void {
    this.warehouseRows.set(rows);
    this.commit(this.element, this.form.getRawValue(), rows);
  }

  /**
   * Ghi cấu hình vào XML. `element` + `value` truyền vào (đã chốt lúc phát sự kiện) chứ KHÔNG đọc
   * lại từ `this` — xem giải thích ở constructor.
   */
  private commit(element: any, value: ReturnType<typeof this.form.getRawValue>, rows: WarehouseSignRoleRow[]): void {
    if (this.readOnly || !element) { return; }
    const userTask = is(element, 'bpmn:UserTask');
    const group = is(element, 'bpmn:SubProcess');
    if (!(userTask || group)) { return; }

    writeStepConfig(this.modelerRef?.current, element, this.buildConfig(element, value, userTask, rows));
  }

  /**
   * Cấu hình ghi xuống XML: field có ô nhập lấy từ form, MỌI field khác lấy lại từ XML đã lưu
   * (`...saved`) — không ép rỗng, không lấy giá trị sót trong form.
   *
   * Bản trước đọc từng field từ form và ép rỗng field "không thuộc" loại phần tử; hệ quả là sửa Nhãn
   * trên cây của một NHÓM làm mất `docType` của nhóm khi Lưu. Nhóm (`SubProcess`) không có người thực
   * hiện ⇒ 3 field vai trò / cấp / hạn luôn rỗng.
   */
  private buildConfig(element: any, value: ReturnType<typeof this.form.getRawValue>, userTask: boolean, rows: WarehouseSignRoleRow[]): StepConfig {
    const saved = readStepConfig(element);
    return {
      ...saved,
      unknown: this.unknownProps,
      docType: value.docType ?? '',
      treeLabel: value.treeLabel ?? '',
      signRole: userTask ? value.signRole ?? '' : '',
      scopeLevel: userTask ? value.scopeLevel ?? '' : '',
      signRoleByWarehouse: userTask ? rows : [],
      dueHours: userTask ? toDueHours(value.dueValue, (value.dueUnit ?? 'HOUR') as DurationUnit) : null,
    };
  }

  private withBlank(options: readonly { value: string; labelKey: string }[], blankKey = 'workflow.taskConfig.noConstraint') {
    return [
      { value: '', label: this.translate.instant(blankKey) },
      ...options.map((o) => ({ value: o.value, label: this.translate.instant(o.labelKey) })),
    ];
  }
}
