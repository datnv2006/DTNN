import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  EventEmitter,
  HostListener,
  Input,
  type OnChanges,
  type OnInit,
  Output,
  type SimpleChanges,
  type TemplateRef,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmMessageComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTreeSelectComponent,
  type ColumnDefinition,
  CommonDialogService,
  StatusBadgeDirective,
  type StatusType,
  ToastService,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, fromApiDate, toApiDate } from '@utils/format-date';
import { stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import { TooltipModule } from 'primeng/tooltip';
import { map } from 'rxjs';
import {
  formatLogDateTime,
  incidentScopeKey,
  incidentTargetSummary,
  incidentStatusKey,
  logContentBadges,
  logPassed,
} from '../../constants/preservation-log.util';
import { QualityFileDownloadService } from '../../../shared/services/quality-file-download.service';
import { PreservationIncidentDialogComponent } from '../preservation-incident-dialog/preservation-incident-dialog.component';
import { formatNumber } from '@utils/format-number';
import { QualityPageHeaderComponent } from '../../../shared/components/quality-page-header/quality-page-header.component';
import { approvalBadgeStatus, getApprovalStatusLabel } from '../../../shared/constants/quality-common.const';
import type { QualityDialogMode, QualityDialogResult, QualityOption } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import { WH_LEVEL, WarehouseTreeIndex } from '../../../shared/utils/warehouse-tree.util';
import {
  type LocationNode,
  buildLocationTree,
  expandPathTo,
  findLocationNode,
  locationPath,
} from '../../constants/preservation-location.util';
import { blockNegativeQtyKey, positiveQtyValidator } from '../../constants/preservation-qty.util';
import {
  PRESERVATION_BOOK_MAX_LENGTH,
  PRESERVATION_BOOK_PERMISSION,
  PRESERVATION_CHECK_TYPE_DOMAIN,
  PRESERVATION_CHECK_TYPE_OPTIONS,
  PRESERVATION_LOG_PERMISSION,
  contractOptionKey,
  extractBrokenRatio,
  getCheckTypeLabel,
  sortCheckTypes,
  getLogStatusLabel,
  matchContractLine,
  resolveContractGoodsId,
  withAdhocCheckType,
} from '../../constants/preservation-book.const';
import type {
  PreservationIncidentDialogData,
  PreservationIncidentFile,
  PreservationBook,
  PreservationBookFormDialogData,
  PreservationBookRequest,
  PreservationContractOption,
  PreservationLog,
  PreservationLogDialogResult,
  PreservationSignDialogData,
} from '../../dto/preservation-book.dto';
import { PreservationBookService } from '../../services/preservation-book.service';
import { PreservationLogDialogComponent } from '../preservation-log-dialog/preservation-log-dialog.component';
import { PreservationSignDialogComponent } from '../preservation-sign-dialog/preservation-sign-dialog.component';

/**
 * TRANG chi tiết **Sổ theo dõi bảo quản** — Mẫu M05-HD (prototype `#viewSoTheoDoiDetail`).
 *
 * Hai khối theo đúng mẫu: **Trang bìa** (trang 1) và **Chi tiết sổ bảo quản** = lưới nhật ký
 * (trang 2–3). Trang riêng chứ không popup: thanh công cụ trên đầu, cụm nút đổi theo trạng thái
 * duyệt.
 *
 * <p>Bìa theo đặc tả 01/10: vị trí kho là MỘT cây chọn "Đơn vị / vị trí lưu kho" (Chi cục → Điểm
 * kho → Nhà kho → Ngăn/Lô, bắt buộc tới Ngăn/Lô); Họ và tên thủ kho tự điền theo Nhà kho và khóa.
 * Ghi chép thêm/sửa/xóa giữ ở FE và ghi xuống cùng lúc Lưu sổ; riêng sổ Đã duyệt + Đã mở thì thêm
 * ghi chép ngay tại màn Xem.</p>
 *
 * <p>Số quyết định nhập (đặc tả 06/10, 12/10 — thay Số hợp đồng của bản 01/10): chọn một dòng hàng của
 * QĐ nhập → tự điền và khóa Loại hàng + Tên hàng. QĐ không có Năm sản xuất / Xuất xứ / Mùa vụ nên 3 ô đó chỉ
 * còn giá trị ở sổ cũ lập theo hợp đồng. Ghi chép bắt buộc ký số mới lưu (PIN gửi kèm, ký ghi `DOC_SIGNATURE`);
 * ghi chép đã ký hủy được (lý do) ở chế độ Xem của modal Ghi chép.</p>
 *
 * <p>Các chỗ CỐ Ý lệch đặc tả:</p>
 * <ol>
 *   <li><b>Tỷ lệ tấm tách từ tên hàng</b> ("tấm X%"); danh mục không có cột riêng. Không có
 *       cụm đó thì ô trống và khóa (BA TuLV13 chốt 06/10).</li>
 *   <li><b>Số lượng · Thời gian nhập · Phương thức bảo quản vẫn cho nhập tay</b>: nguồn tự điền là
 *       khối kho (`STOCK_INVENTORY`…) đang 0 dòng trên DEV; khóa thật thì không lập được sổ nào.</li>
 *   <li><b>Không có quét QR, đồng hồ 15 phút</b>: đặc tả đánh dấu [Mô phỏng].</li>
 * </ol>
 */
@Component({
  selector: 'dtnn-preservation-book-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmTreeSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmCheckboxComponent,
    CmmTextDirective,
    CDTNNTableModule,
    StatusBadgeDirective,
    QualityPageHeaderComponent,
    CmmMessageComponent,
    TooltipModule,
  ],
  templateUrl: './preservation-book-form-dialog.component.html',
  styleUrl: './preservation-book-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationBookFormDialogComponent implements OnInit, OnChanges {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(PreservationBookService);
  private readonly optionService = inject(QualityOptionService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly fileDownload = inject(QualityFileDownloadService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  /** Dữ liệu màn truyền vào — chế độ và bản ghi đang mở. */
  @Input({ required: true }) data!: PreservationBookFormDialogData;

  @Output() readonly saved = new EventEmitter<QualityDialogResult<PreservationBook>>();
  @Output() readonly cancelled = new EventEmitter<void>();
  @Output() readonly deleteRequested = new EventEmitter<void>();
  @Output() readonly submitRequested = new EventEmitter<PreservationBook>();
  @Output() readonly approveRequested = new EventEmitter<PreservationBook>();
  @Output() readonly rejectRequested = new EventEmitter<PreservationBook>();
  @Output() readonly previewRequested = new EventEmitter<PreservationBook>();
  /** "Xem văn bản" ở Thêm mới / Chỉnh sửa: dữ liệu form chưa lưu — facade mở popup Xem trước, không validate, không lưu. */
  @Output() readonly draftPreviewRequested = new EventEmitter<PreservationBookRequest>();
  /** Đóng sổ / Mở lại sổ ở toolbar màn Xem (md dòng 146-147): facade hỏi xác nhận rồi gọi API. */
  @Output() readonly closeRequested = new EventEmitter<PreservationBook>();
  @Output() readonly reopenRequested = new EventEmitter<PreservationBook>();

  readonly maxLength = PRESERVATION_BOOK_MAX_LENGTH;

  readonly mode = signal<QualityDialogMode>('add');
  /** Bản ghi đang mở — cập nhật lại sau mỗi lần lưu/duyệt để nút và badge đổi theo. */
  readonly record = signal<PreservationBook | null>(null);
  readonly submitting = signal(false);
  /**
   * Dải thông báo ĐẦU FORM (So-bao-quan.md dòng 134; tester TC_QLCL_STDBQ_0140/0123): khi Lưu / Lưu và gửi duyệt, hiện LỖI
   * ĐẦU TIÊN theo thứ tự md (Đơn vị/vị trí lưu kho → Số hợp đồng → Loại hàng → Tên hàng → Số lượng → Họ và tên thủ kho), và
   * cả lỗi backend trả về khi từ chối lưu (vd đã có sổ hiệu lực cho lô + mặt hàng).
   */
  readonly formError = signal<string | null>(null);

  private readonly baseCategoryOptions = signal<QualityOption<number>[]>([]);
  /**
   * Loại hàng chọn được = danh mục đang hiệu lực + loại của dòng hợp đồng đang chọn (kể cả loại đã hết hiệu lực):
   * thiếu loại đó thì ô hiện TRỐNG dù hợp đồng đã gắn loại hàng (tester 16/10).
   */
  readonly goodsCategoryOptions = computed(() => withContractCategory(this.baseCategoryOptions(), this.contractLine()));
  /** Cây "Đơn vị / vị trí lưu kho" và nút đang chọn (cmm-treeselect giữ cả nút, form chỉ giữ id). */
  readonly locationNodes = signal<LocationNode[]>([]);
  readonly locationNode = signal<LocationNode | null>(null);
  /** Nhà kho chọn được nhưng Danh mục kho chưa khai thủ kho — báo ngay dưới ô, chặn Lưu. */
  readonly keeperMissing = signal(false);
  /** Danh sách Tên hàng đã nạp và Loại hàng mà nó thuộc về — nguồn của `goodsOptions`. */
  private readonly loadedGoods = signal<{ categoryId: number | null; options: QualityOption<number>[] }>({
    categoryId: null,
    options: [],
  });
  /**
   * Tên hàng theo Loại hàng đang chọn + mặt hàng của dòng hợp đồng nếu danh mục không còn liệt kê (hết hiệu lực…) — để ô
   * không hiện "No results found" khi hợp đồng đã gắn hàng (tester 16/10). Tính toán nên không phụ thuộc thứ tự nạp
   * giữa danh mục hàng và danh sách hợp đồng.
   */
  readonly goodsOptions = computed(() =>
    withContractGoods(this.loadedGoods().options, this.contractLine(), this.loadedGoods().categoryId),
  );
  readonly checkTypeOptions = signal<QualityOption<string>[]>(PRESERVATION_CHECK_TYPE_OPTIONS);
  /** Ô Số hợp đồng — mỗi dòng hàng của hợp đồng là một lựa chọn. */
  readonly contractOptions = signal<PreservationContractOption[]>([]);
  /** Dòng hàng hợp đồng đang chọn — nguồn tự điền và khóa Loại hàng + Tên hàng. */
  readonly contractLine = signal<PreservationContractOption | null>(null);
  /** Người dùng vừa bỏ chọn Số hợp đồng (bấm ×): 3 ô tách không còn mượn giá trị đã lưu của sổ — xem `goodsDetailInfo`. */
  private readonly contractCleared = signal(false);
  /** Ô Đơn vị tính đang giữ giá trị TỰ ĐIỀN theo hợp đồng (khóa) — bỏ chọn hợp đồng thì xóa, không đụng chữ người dùng tự nhập. */
  private uomFromContract = false;
  /**
   * Tên Loại hàng + Tên hàng hiện hành của bìa — theo dòng hợp đồng đang chọn, mở lại sổ đã lưu thì theo bản ghi; vừa bỏ chọn
   * Số hợp đồng thì trống. Nguồn quyết định ô tách nào hiện (So-bao-quan.md dòng 100-103).
   */
  private readonly goodsTexts = computed(() => {
    if (this.contractCleared()) {
      return { category: null, goods: null };
    }
    const line = this.contractLine();
    const record = this.record();
    return {
      category: line?.goodsCategoryName ?? record?.goodsCategoryName ?? null,
      goods: line?.goodsName ?? record?.goodsName ?? null,
    };
  });
  /** Gạo / Thóc / khác — Tỷ lệ tấm chỉ hiện khi Gạo, Mùa vụ khi Gạo hoặc Thóc (tester TC_QLCL_STDBQ_0114). */
  readonly goodsKind = computed(() => preservationGoodsKind(this.goodsTexts().category, this.goodsTexts().goods));
  /** Năm sản xuất / Xuất xứ chỉ hiện khi đã có Tên hàng. */
  readonly hasGoodsName = computed(() => !!(this.goodsTexts().goods ?? '').trim());
  /** Ô "Đơn vị / vị trí lưu kho" hiển thị "Điểm kho / Nhà kho / Ngăn / Lô" của nút đã chọn (md dòng 95). */
  readonly locationLabel = computed(() => locationPath(this.locationNodes(), this.locationNode()?.data?.id));

  /** Ghi chép giữ ở FE, ghi xuống server SAU khi sổ đã có id. */
  readonly logs = signal<PreservationLog[]>([]);
  private readonly logOrderCol = viewChild<TemplateRef<unknown>>('logOrderCol');
  private readonly logDateCol = viewChild<TemplateRef<unknown>>('logDateCol');
  private readonly logCheckTypeCol = viewChild<TemplateRef<unknown>>('logCheckTypeCol');
  private readonly logPerformerCol = viewChild<TemplateRef<unknown>>('logPerformerCol');
  private readonly logTextCol = viewChild<TemplateRef<unknown>>('logTextCol');
  private readonly logStatusCol = viewChild<TemplateRef<unknown>>('logStatusCol');
  private readonly logContentCol = viewChild<TemplateRef<unknown>>('logContentCol');
  private readonly logResultCol = viewChild<TemplateRef<unknown>>('logResultCol');
  private readonly logIncidentCol = viewChild<TemplateRef<unknown>>('logIncidentCol');
  private readonly logIncidentStatusCol = viewChild<TemplateRef<unknown>>('logIncidentStatusCol');
  private readonly logIncidentScopeCol = viewChild<TemplateRef<unknown>>('logIncidentScopeCol');
  private readonly logCancelReasonCol = viewChild<TemplateRef<unknown>>('logCancelReasonCol');
  private readonly logActionCol = viewChild<TemplateRef<unknown>>('logActionCol');
  /**
   * Cột bảng CHI TIẾT SỔ BẢO QUẢN theo đặc tả 21/10: STT · Ngày kiểm tra · Loại kiểm tra · Người thực hiện · Nội dung
   * kiểm tra · Kết quả kiểm tra · Xử lý sự cố · Trạng thái xử lý · Phạm vi xử lý · Ghi chú & Cảnh báo · Trạng thái · Lý do
   * hủy · Thao tác.
   */
  readonly logColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
        { header: 'common.order', field: '', width: '56px', customTemplate: this.logOrderCol(), ...cell },
        { header: 'qualityPreservationBook.column.logDate', field: 'logDate', width: '150px', customTemplate: this.logDateCol(), ...cell },
        { header: 'qualityPreservationBook.column.checkType', field: 'checkType', width: '130px', customTemplate: this.logCheckTypeCol(), ...cell },
        { header: 'qualityPreservationBook.column.performer', field: 'performer', width: '190px', customTemplate: this.logPerformerCol(), ...cell },
        { header: 'qualityPreservationBook.column.logContent', field: 'items', width: '220px', customTemplate: this.logContentCol(), ...cell },
        { header: 'qualityPreservationBook.column.checkResult', field: 'result', width: '120px', customTemplate: this.logResultCol(), ...cell },
        { header: 'qualityPreservationBook.column.incident', field: 'hasIncident', width: '100px', customTemplate: this.logIncidentCol(), ...cell },
        { header: 'qualityPreservationBook.column.incidentStatus', field: 'incidentStatus', width: '120px', customTemplate: this.logIncidentStatusCol(), ...cell },
        { header: 'qualityPreservationBook.column.incidentScope', field: 'incidentScope', width: '170px', customTemplate: this.logIncidentScopeCol(), ...cell },
        { header: 'qualityPreservationBook.column.logResult', field: 'note', width: '200px', customTemplate: this.logTextCol(), ...cell },
        { header: 'qualityPreservationBook.column.logRowStatus', field: 'status', width: '110px', customTemplate: this.logStatusCol(), ...cell },
        { header: 'qualityPreservationBook.column.cancelReason', field: 'cancelReason', width: '180px', customTemplate: this.logCancelReasonCol(), ...cell },
        { header: 'common.action', field: '', width: '170px', isAction: true, customTemplate: this.logActionCol(), ...cell },
    ];
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  /** Ghi chép đã lưu mà người dùng vừa xóa khỏi lưới — xóa thật khi bấm Lưu. */

  private tree = new WarehouseTreeIndex([]);

  readonly isView = computed(() => this.mode() === 'view');
  readonly isEdit = computed(() => !!this.record()?.id);
  readonly approvalStatus = computed(() => this.record()?.approvalStatus ?? 'DuThao');
  readonly logStatus = computed(() => this.record()?.logStatus ?? 'chua-mo');

  readonly canEdit = computed(() => PRESERVATION_BOOK_PERMISSION.canEdit(this.approvalStatus()));
  readonly canSubmit = computed(() => this.isEdit() && PRESERVATION_BOOK_PERMISSION.canSubmit(this.approvalStatus()));
  readonly canApprove = computed(() => this.isEdit() && PRESERVATION_BOOK_PERMISSION.canDecide(this.approvalStatus(), this.record()?.canSign));
  readonly canDelete = computed(() => this.isEdit() && PRESERVATION_BOOK_PERMISSION.canDelete(this.approvalStatus()));

  /**
   * Toolbar màn Xem (md dòng 146-147): bìa Đã duyệt + sổ Đã mở → "Đóng sổ"; sổ Đã đóng → "Mở lại sổ", ẨN khi đã có sổ hiệu lực
   * khác cho cùng lô + mặt hàng (cờ `reopenBlocked` backend tính).
   */
  readonly canCloseBook = computed(
    () => this.isView() && this.approvalStatus() === 'DaDuyet' && PRESERVATION_LOG_PERMISSION.canClose(this.record()),
  );
  readonly canReopenBook = computed(
    () => this.isView() && this.approvalStatus() === 'DaDuyet' && PRESERVATION_LOG_PERMISSION.canReopen(this.record()),
  );

  /** Lý do từ chối mới nhất — hiện dải cảnh báo đầu trang để người lập biết phải sửa gì. */
  readonly rejectReason = computed(() =>
    this.approvalStatus() === 'TuChoi' ? (this.record()?.rejectReason ?? '').trim() : '',
  );

  readonly form = this.fb.group({
    // Số sổ backend sinh theo quy tắc Danh mục chứng từ — luôn khóa, xem `applyModeToForm`.
    bookNo: [''],
    /** Khóa dòng hàng hợp đồng (`contractOptionKey`) — lưu xuống DB là `contractNo` của dòng đó. */
    contractKey: [null as string | null, Validators.required],
    /** Nút LÁ của cây vị trí (Lô, hoặc Ngăn chưa chia lô) — đúng `WAREHOUSE_ID` lưu xuống DB. */
    locationId: [null as number | null, Validators.required],
    /** Tự điền theo Nhà kho, luôn khóa — xem `applyModeToForm`, `fetchStockInfo`. */
    keeper: ['', [Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.keeper)]],
    goodsCategoryId: [null as number | null, Validators.required],
    goodsId: [null as number | null, Validators.required],
    /**
     * Số lượng BẮT BUỘC và > 0 (md: Số lượng nằm trong validate bắt buộc của bìa; tester 16/10: "số thực dương lớn hơn
     * 0"). Backend chặn cùng điều kiện. Vẫn cho nhập tay — xem ghi chú đầu file.
     */
    qty: [null as number | null, [Validators.required, positiveQtyValidator]],
    uom: ['', Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.uom)],
    importFromDate: [null as Date | null],
    importToDate: [null as Date | null],
    preservationMethod: ['', Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.preservationMethod)],
  });

  /** Nút LÁ lưu xuống DB (`warehouseId`): Lô nếu Ngăn đã chia lô, không thì chính Ngăn. */
  private leafWarehouseId(): number | null {
    return this.form.getRawValue().locationId ?? null;
  }

  ngOnInit(): void {
    this.mode.set(this.data?.mode ?? 'add');
    this.record.set(this.data?.editData ?? null);
    this.loadOptions();
    this.setupListeners();
    this.applyInitialData();
    this.applyModeToForm();
    const id = this.data?.editData?.id;
    if (id) {
      this.loadLogs(id);
    }
  }

  /**
   * Sau Gửi duyệt / Phê duyệt / Từ chối, facade đẩy bản ghi MỚI vào `data` nhưng `ngOnInit` đã
   * chạy xong từ lâu — chỉ cập nhật `record` thì badge và cụm nút mới đổi theo. KHÔNG patch lại
   * form ở đây: người dùng có thể đang sửa dở, ghi đè là mất dữ liệu họ vừa nhập.
   *
   * Đang Sửa mà bản ghi mới hết quyền sửa (vừa Lưu và gửi duyệt → Chờ duyệt) thì chuyển về Xem,
   * không để form mở khóa cùng nút Lưu cho một sổ backend sẽ từ chối cập nhật.
   */
  ngOnChanges(changes: SimpleChanges): void {
    if (changes['data'] && !changes['data'].firstChange) {
      this.record.set(this.data?.editData ?? null);
      if (!this.isView() && this.isEdit() && !this.canEdit()) {
        this.mode.set('view');
        this.applyModeToForm();
      }
    }
  }

  // ----- Nguồn dữ liệu --------------------------------------------------------------------------

  private loadOptions(): void {
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.baseCategoryOptions.set(options),
        error: () => this.baseCategoryOptions.set([]),
      });

    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => {
          this.tree = new WarehouseTreeIndex(roots);
          this.locationNodes.set(buildLocationTree(roots));
          // Cây về SAU khi form đã có khóa (chế độ sửa) — hiện lại vị trí đã lưu.
          this.syncLocation(this.form.getRawValue().locationId ?? this.record()?.warehouseId ?? null);
        },
        error: () => this.locationNodes.set([]),
      });

    // Loại kiểm tra lấy từ Danh mục dùng chung `STORAGE_CHECK` + "Đột xuất"; chưa khai thì dùng 6 giá trị của đặc tả.
    this.optionService
      .domainOptions(PRESERVATION_CHECK_TYPE_DOMAIN, PRESERVATION_CHECK_TYPE_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.checkTypeOptions.set(sortCheckTypes(withAdhocCheckType(options))));

    this.service
      .contracts()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => {
        this.contractOptions.set(withSavedContract(options, this.record()));
        // Danh sách về SAU khi form đã có khóa (chế độ sửa) — gắn lại dòng hàng để hiện 4 ô tự điền.
        this.syncContractLine();
        this.applyGoodsLock();
      });

  }

  private findContractLine(key?: string | null): PreservationContractOption | null {
    return matchContractLine(this.contractOptions(), key);
  }

  /**
   * Gắn lại dòng hợp đồng cho khóa đang lưu trong form. Khớp được dòng không mã hàng (sổ đã tự chọn Tên hàng)
   * thì đổi khóa về dòng đó để ô Số hợp đồng hiện đúng lựa chọn.
   */
  private syncContractLine(): void {
    const key = this.form.getRawValue().contractKey;
    const line = this.findContractLine(key);
    this.contractLine.set(line);
    if (line && line.key !== key) {
      this.form.patchValue({ contractKey: line.key }, { emitEvent: false });
    }
    // Mở lại sổ đã lưu: ĐVT trống hoặc đúng bằng ĐVT của hợp đồng thì coi là tự điền (khóa); sổ đã nhập đơn vị khác thì giữ.
    const current = (this.form.getRawValue().uom ?? '').trim();
    if (line?.uom && (!current || current === line.uom)) {
      this.form.patchValue({ uom: line.uom }, { emitEvent: false });
      this.uomFromContract = true;
    }
    this.applyUomLock();
  }

  /**
   * Chọn Số hợp đồng → tự điền Loại hàng + Tên hàng theo dòng hàng và KHÓA hai ô đó (BA 14/10, câu 16).
   * Dòng hợp đồng chưa gắn loại hàng thì mở khóa để người dùng tự chọn — khóa trống là chặn lập sổ.
   *
   * Bấm × ở ô Số hợp đồng (tester 16/10) hoặc đổi sang dòng không có loại hàng: dữ liệu tự điền của hợp đồng trước
   * phải về TRỐNG cùng lúc — Loại hàng, Tên hàng, và 3 ô tách (Mùa vụ, Năm SX, Xuất xứ, đọc từ `goodsDetailInfo`).
   * Trước đây chỉ đổi dòng hợp đồng mà giữ nguyên giá trị cũ, còn hai combobox thì bị mở khóa.
   */
  handleContractChange(key: string | null): void {
    const previous = this.contractLine();
    const line = this.findContractLine(key);
    this.contractLine.set(line);
    this.contractCleared.set(!line);
    if (line?.goodsCategoryId != null) {
      // Tên hàng chọn sau khi danh mục về (`applyContractGoods`).
      this.form.patchValue({ goodsCategoryId: line.goodsCategoryId, goodsId: null }, { emitEvent: false });
      this.loadGoods(line.goodsCategoryId);
    } else if (!line || previous?.goodsCategoryId != null) {
      this.form.patchValue({ goodsCategoryId: null, goodsId: null }, { emitEvent: false });
      this.loadedGoods.set({ categoryId: null, options: [] });
    }
    this.applyContractUom(line);
    this.applyGoodsLock();
    if (line && line.goodsCategoryId == null && !this.isView()) {
      // Dòng hợp đồng chưa gắn Loại hàng/Tên hàng trong Danh mục hàng (dữ liệu đồng bộ): hai ô mở khóa để chọn tay —
      // báo rõ lý do thay vì để người dùng thấy ô trống mà không biết vì sao.
      this.toastService.warn(
        this.translate.instant('qualityPreservationBook.message.contractGoodsUnmapped', { no: line.contractNo }),
      );
    }
  }

  /**
   * Đơn vị tính theo dòng hợp đồng (tester 16/10: ô luôn trống): có thì điền + khóa; hợp đồng bỏ chọn hoặc dòng không có
   * đơn vị thì xóa giá trị ĐÃ tự điền trước đó và mở ô cho nhập tay. Giá trị người dùng tự nhập không bị xóa.
   */
  private applyContractUom(line: PreservationContractOption | null): void {
    if (line?.uom) {
      this.form.patchValue({ uom: line.uom }, { emitEvent: false });
      this.uomFromContract = true;
    } else if (this.uomFromContract) {
      this.form.patchValue({ uom: '' }, { emitEvent: false });
      this.uomFromContract = false;
    }
    this.applyUomLock();
  }

  private applyUomLock(): void {
    if (this.isView()) {
      return;
    }
    if (this.uomFromContract) {
      this.form.controls.uom.disable({ emitEvent: false });
    } else {
      this.form.controls.uom.enable({ emitEvent: false });
    }
  }

  /**
   * Loại hàng khóa khi hợp đồng có loại hàng; Tên hàng chỉ khóa khi tìm được hàng của hợp đồng trong
   * danh mục và ô đang giữ đúng hàng đó — khóa một ô trống là sổ lưu mất tên hàng. Chưa chọn (hoặc vừa bỏ) Số hợp
   * đồng thì cả hai khóa: đặc tả "Loại hàng / Tên hàng — khóa, không chọn/nhập tay", chỉ tự điền theo hợp đồng. Chế
   * độ Xem thì cả form đã khóa.
   */
  private applyGoodsLock(): void {
    if (this.isView()) {
      return;
    }
    const line = this.contractLine();
    if (!line) {
      this.toggleControl('goodsCategoryId', true);
      this.toggleControl('goodsId', true);
      return;
    }
    const categoryLocked = line.goodsCategoryId != null;
    const contractGoodsId = categoryLocked ? resolveContractGoodsId(line, this.goodsOptions()) : null;
    const goodsLocked = contractGoodsId != null && this.form.getRawValue().goodsId === contractGoodsId;
    this.toggleControl('goodsCategoryId', categoryLocked);
    this.toggleControl('goodsId', goodsLocked);
  }

  private toggleControl(name: 'goodsCategoryId' | 'goodsId', locked: boolean): void {
    const control = this.form.controls[name];
    if (locked) {
      control.disable({ emitEvent: false });
    } else {
      control.enable({ emitEvent: false });
    }
  }

  /** Danh mục Tên hàng đã về → điền hàng của hợp đồng (nếu ô còn trống) rồi tính lại khóa. */
  private applyContractGoods(): void {
    const line = this.contractLine();
    const raw = this.form.getRawValue();
    if (!this.isView() && line?.goodsCategoryId != null && raw.goodsCategoryId === line.goodsCategoryId) {
      const goodsId = resolveContractGoodsId(line, this.goodsOptions());
      if (goodsId != null && raw.goodsId == null) {
        this.form.patchValue({ goodsId }, { emitEvent: false });
      }
    }
    this.applyGoodsLock();
  }

  private loadGoods(goodsCategoryId?: number | null): void {
    if (goodsCategoryId == null) {
      this.loadedGoods.set({ categoryId: null, options: [] });
      return;
    }
    this.optionService
      .goodsOptions(goodsCategoryId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => {
          this.loadedGoods.set({ categoryId: goodsCategoryId, options });
          this.applyContractGoods();
        },
        error: () => {
          this.loadedGoods.set({ categoryId: goodsCategoryId, options: [] });
          this.applyGoodsLock();
        },
      });
  }

  /**
   * Hiện lại vị trí đã lưu trên cây: chọn đúng nút và mở sẵn các cấp cha. Cây có thể về SAU
   * `applyInitialData` nên gọi ở cả hai chỗ — nút chưa có trên cây thì chỉ giữ id trong form.
   */
  private syncLocation(leafId: number | null): void {
    this.form.patchValue({ locationId: leafId }, { emitEvent: false });
    const nodes = this.locationNodes();
    expandPathTo(nodes, leafId);
    this.locationNode.set(findLocationNode(nodes, leafId));
  }

  /**
   * Chọn trên cây. Chỉ nút LÁ (Lô / Ngăn chưa chia lô) chọn được — nút cha khai `selectable: false`
   * nên PrimeNG không phát sự kiện cho chúng.
   */
  handleLocationSelect(node: LocationNode | null | undefined): void {
    const id = node?.selectable === false ? null : (node?.data?.id ?? null);
    this.form.patchValue({ locationId: id });
    this.form.controls.locationId.markAsTouched();
    // Cây vị trí không phải ControlValueAccessor nên `patchValue` không tự đánh dấu "đã sửa" — làm tay để Hủy hỏi xác nhận.
    this.form.controls.locationId.markAsDirty();
    this.locationNode.set(id == null ? null : (node ?? null));
    this.fetchStockInfo(id);
  }

  handleLocationClear(): void {
    this.handleLocationSelect(null);
  }

  /** Ô Số lượng: chặn phím "-", "+", "e" — xem `blockNegativeQtyKey`. */
  handleQtyKeydown(event: KeyboardEvent): void {
    blockNegativeQtyKey(event);
  }

  /**
   * Bấm vào TÊN một nút cha (Chi cục / Điểm kho / Nhà kho / Ngăn đã chia lô) thì bung/thu cấp con —
   * đặc tả: "bấm nút cha tự bung cấp con". PrimeNG bỏ qua cú bấm vào nút `selectable: false`, nên
   * bắt ở mức document rồi bấm hộ nút mũi tên của chính nút đó. Chỉ áp cho panel của cây này
   * (`panelStyleClass` = `preservation-location-panel`).
   */
  @HostListener('document:click', ['$event'])
  toggleParentOnClick(event: MouseEvent): void {
    const target = event.target as HTMLElement | null;
    if (!target?.closest?.('.preservation-location-panel')) {
      return;
    }
    const content = target.closest('.p-tree-node-content');
    if (!content || content.classList.contains('p-tree-node-selectable')) {
      return;
    }
    // Bấm thẳng vào mũi tên thì PrimeNG đã tự xử lý.
    if (target.closest('[data-pc-section="nodetogglebutton"]')) {
      return;
    }
    content.querySelector<HTMLElement>('[data-pc-section="nodetogglebutton"]')?.click();
  }

  private setupListeners(): void {
    const controls = this.form.controls;
    // Đổi Loại hàng → nạp lại Tên hàng và bỏ tên hàng cũ (không còn thuộc loại mới).
    controls.goodsCategoryId.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((value) => {
      this.form.patchValue({ goodsId: null }, { emitEvent: false });
      this.loadGoods(value);
    });
    controls.contractKey.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => this.handleContractChange(value));
  }

  /**
   * Tự điền trang bìa theo nút kho vừa chọn.
   *
   * CHỈ điền vào ô đang TRỐNG: người dùng có thể đã tự nhập (khối kho rỗng nên chuyện này là bình
   * thường, không phải ngoại lệ) — ghi đè là xóa việc họ vừa làm. Đổi nút kho mà muốn lấy lại số
   * liệu mới thì xóa ô đó rồi chọn lại.
   */
  private fetchStockInfo(warehouseId?: number | null): void {
    if (warehouseId == null) {
      this.form.patchValue({ keeper: '' }, { emitEvent: false });
      this.keeperMissing.set(false);
      return;
    }
    this.service
      .stockInfo(warehouseId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (info) => {
          // Thủ kho LUÔN theo Nhà kho vừa chọn (ô khóa, không có gì của người dùng để giữ lại).
          const keeper = (info.keeper ?? '').trim();
          this.form.patchValue({ keeper }, { emitEvent: false });
          this.keeperMissing.set(!keeper);
          this.fillEmptyFields({
            // Loại hàng + Tên hàng theo Số quyết định nhập (đặc tả 12/10), không lấy theo tồn kho.
            preservationMethod: info.preservationMethod,
            qty: info.qty,
            uom: info.uom,
            importFromDate: fromApiDate(info.importFromDate),
            importToDate: fromApiDate(info.importToDate),
          });
        },
        // Không có tồn kho là trạng thái BÌNH THƯỜNG trên DEV — để người dùng nhập tay, không toast.
        error: () => undefined,
      });
  }

  /**
   * Điền phần tự điền vào những ô đang TRỐNG.
   *
   * Không ghi đè ô đã có giá trị: khối kho rỗng nên người dùng tự nhập là chuyện thường, ghi đè là
   * xóa việc họ vừa làm. Muốn lấy lại số liệu mới thì xóa ô đó rồi chọn lại Lô/Ngăn.
   */
  private fillEmptyFields(values: Record<string, unknown>): void {
    const current = this.form.getRawValue() as Record<string, unknown>;
    const patch: Record<string, unknown> = {};
    for (const [key, value] of Object.entries(values)) {
      if (!isBlank(value) && isBlank(current[key])) {
        patch[key] = value;
      }
    }
    if (Object.keys(patch).length) {
      this.form.patchValue(patch, { emitEvent: false });
    }
  }

  private applyInitialData(data: PreservationBook | null | undefined = this.data?.editData): void {
    if (!data) {
      return;
    }
    this.form.patchValue(
      {
        bookNo: data.bookNo ?? '',
        contractKey: data.contractNo ? contractOptionKey(data.contractNo, data.goodsId) : null,
        keeper: data.keeper ?? '',
        goodsCategoryId: data.goodsCategoryId ?? null,
        goodsId: data.goodsId ?? null,
        qty: data.qty ?? null,
        uom: data.uom ?? '',
        importFromDate: fromApiDate(data.importFromDate),
        importToDate: fromApiDate(data.importToDate),
        preservationMethod: data.preservationMethod ?? '',
      },
      { emitEvent: false },
    );
    this.loadGoods(data.goodsCategoryId);
    this.syncLocation(data.warehouseId ?? null);
    this.syncContractLine();
  }

  /**
   * Áp trạng thái khóa ô theo chế độ.
   *
   * Gọi trong `ngOnInit` chứ không khai `disabled` lúc dựng form: `@Input` chỉ có giá trị SAU khi
   * constructor chạy xong, khai sẵn thì ở chế độ Xem mọi ô vẫn mở.
   */
  private applyModeToForm(): void {
    if (this.isView()) {
      this.form.disable({ emitEvent: false });
      return;
    }
    this.form.enable({ emitEvent: false });
    this.form.get('bookNo')?.disable({ emitEvent: false });
    // Thủ kho tự điền theo Nhà kho trên cây vị trí — đặc tả 01/10: khóa, không chọn tay.
    this.form.get('keeper')?.disable({ emitEvent: false });
    this.applyGoodsLock();
    this.applyUomLock();
  }

  private loadLogs(bookId: number): void {
    this.service
      .logs(bookId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.logs.set(rows),
        error: () => this.logs.set([]),
      });
  }

  // ----- Thông tin suy ra -----------------------------------------------------------------------

  /** Chi cục DTNN khu vực — đặc tả: chỉ hiện trên bản Xem trước/In, nên không vẽ ô trên form. */
  readonly branchName = computed(() => this.tree.ancestorName(this.leafWarehouseId(), WH_LEVEL.BRANCH));

  get title(): string {
    if (this.isView()) {
      return this.translate.instant('qualityPreservationBook.form.viewTitle');
    }
    const key = this.isEdit() ? 'qualityPreservationBook.form.editTitle' : 'qualityPreservationBook.form.addTitle';
    return this.translate.instant(key);
  }

  get approvalBadge(): StatusType {
    return approvalBadgeStatus(this.approvalStatus());
  }

  get approvalLabel(): string {
    return getApprovalStatusLabel(this.approvalStatus());
  }

  get logStatusLabel(): string {
    return getLogStatusLabel(this.logStatus());
  }

  /** Đã mở = xanh, Đã đóng = xám, Chưa mở = trung tính — dùng token badge có sẵn. */
  get logStatusBadge(): StatusType {
    if (this.logStatus() === 'da-mo') {
      return approvalBadgeStatus('DaDuyet');
    }
    return approvalBadgeStatus(this.logStatus() === 'da-dong' ? 'DaHuy' : 'DuThao');
  }

  /**
   * 4 ô "tách từ Tên hàng" — chỉ đọc. Tỷ lệ tấm tách từ tên hàng hợp đồng; Năm SX / Xuất xứ / Mùa vụ lấy từ dòng
   * hàng hợp đồng vừa chọn, mở lại sổ đã lưu thì lấy từ bản ghi (backend tra sẵn theo Số HĐ).
   */
  readonly goodsDetailInfo = computed(() => {
    const line = this.contractLine();
    // Đã bấm × ở Số hợp đồng thì KHÔNG mượn giá trị đã lưu của sổ nữa — 3 ô này phải về trống cùng Loại hàng/Tên hàng.
    const record = this.contractCleared() ? null : this.record();
    return {
      brokenRatio: extractBrokenRatio(line?.goodsName),
      manufactureYear: line?.manufactureYear ?? record?.manufactureYear ?? null,
      origin: line?.origin ?? record?.origin ?? null,
      cropSeason: line?.cropSeason ?? record?.cropSeason ?? null,
    };
  });

  // ----- Lưới nhật ký ---------------------------------------------------------------------------

  /**
   * "+ Thêm ghi chép" (So-bao-quan.md, bug tester 26/10): chỉ thêm được khi bìa sổ Đã duyệt + Đã mở, ở màn Xem.
   * Thêm mới / Sửa (bìa Dự thảo): nút hiện nhưng khóa kèm tooltip — xem template. Sổ khác: ẩn.
   */
  readonly canAddLog = computed(
    () => this.isView() && this.approvalStatus() === 'DaDuyet' && PRESERVATION_LOG_PERMISSION.canAddLog(this.record()),
  );

  handleAddLog(): void {
    if (this.leafWarehouseId() == null) {
      // Đặc tả: "Vui lòng chọn Kho và Lô/Ngăn trước khi thêm ghi chép bảo quản."
      this.toastService.warn(this.translate.instant('qualityPreservationBook.message.pickWarehouseFirst'));
      return;
    }
    this.openLogDialog('add');
  }

  handleViewLog(row: PreservationLog): void {
    this.openLogDialog('view', row);
  }

  private openLogDialog(mode: QualityDialogMode, editData?: PreservationLog): void {
    const book = this.currentBookContext();
    this.dialogService
      .openDialog(
        PreservationLogDialogComponent,
        {
          mode,
          book,
          editData,
          checkTypeOptions: this.checkTypeOptions(),
          // Chỉ tiêu nạp theo Loại hàng + Tên hàng của SỔ và Loại kiểm tra vừa chọn trong modal.
          loadCriteria: (checkType: string) => this.service.criteria(book.goodsCategoryId, book.goodsId, checkType),
          // "Hủy bản ghi" gọi API ngay — chỉ với ghi chép đã có trên server của sổ đã lưu.
          allowCancel: !!this.record()?.id && !!editData?.id,
          openIncidentFile: (file: PreservationIncidentFile) => this.fileDownload.open(file.fileId, file.fileName),
          // Người thực hiện + Chức danh của ghi chép MỚI = thủ kho phụ trách lô/ngăn/kho: Họ tên (không phải tên đăng
          // nhập) và chức vụ, chỉ đọc — nạp theo nút kho của sổ (cùng API tự điền bìa).
          loadPerformer:
            book.warehouseId == null
              ? undefined
              : () =>
                  this.service
                    .stockInfo(book.warehouseId as number)
                    .pipe(map((info) => ({ name: info.keeper, position: info.keeperPosition }))),
        },
        { width: '980px' },
      )
      .subscribe((value) => {
        const result = value as PreservationLogDialogResult | null;
        if (result?.cancelReason && editData?.id) {
          this.cancelLog(editData, result.cancelReason);
          return;
        }
        if (!result?.record) {
          return;
        }
        // Ghi chép chỉ thêm ở màn Xem của sổ Đã mở — gọi thẳng API thêm ghi chép.
        if (this.isView()) {
          this.addLogToOpenBook(result.record);
        }
      });
  }

  /**
   * Hủy ghi chép đã ký (đặc tả 12/10): ghi ngay lên server rồi chỉ thay ĐÚNG dòng đó trên lưới bằng bản trả về —
   * không nạp lại cả lưới để giữ các dòng đang sửa dở chưa Lưu sổ.
   */
  private cancelLog(row: PreservationLog, reason: string): void {
    const bookId = this.record()?.id;
    if (!bookId || !row.id) {
      return;
    }
    this.submitting.set(true);
    this.service.cancelLog(bookId, row.id, reason).subscribe({
      next: (saved) => {
        this.submitting.set(false);
        this.toastService.success(this.translate.instant('qualityPreservationBook.message.cancelLogSuccess'));
        this.logs.update((rows) => rows.map((item) => (item.id === row.id ? { ...item, ...saved, dirty: false } : item)));
      },
      // AppInterceptor đã hiện toast lỗi từ backend.
      error: () => this.submitting.set(false),
    });
  }

  /** Sổ Đã duyệt + Đã mở: ghi chép được ghi NGAY (màn Xem không có nút Lưu), rồi nạp lại lưới. */
  private addLogToOpenBook(log: PreservationLog): void {
    const bookId = this.record()?.id;
    if (!bookId) {
      return;
    }
    this.submitting.set(true);
    this.service.addLog(bookId, log).subscribe({
      next: () => {
        this.submitting.set(false);
        this.toastService.success(this.translate.instant('qualityPreservationBook.message.addLogSuccess'));
        this.loadLogs(bookId);
      },
      // AppInterceptor đã hiện toast lỗi từ backend.
      error: () => this.submitting.set(false),
    });
  }

  /**
   * Ngữ cảnh truyền sang modal Ghi chép: sổ đã lưu thì dùng bản ghi thật, sổ mới thì dựng tạm từ
   * form để modal vẫn hiện đúng Lô/Ngăn/Kho, loại hàng và người thực hiện.
   */
  private currentBookContext(): PreservationBook {
    const raw = this.form.getRawValue();
    const current = this.record();
    return {
      ...(current ?? ({ id: 0 } as PreservationBook)),
      warehouseId: this.leafWarehouseId(),
      lotName: this.tree.ancestorName(raw.locationId, WH_LEVEL.LOT),
      compartmentName: this.tree.ancestorName(raw.locationId, WH_LEVEL.COMPARTMENT),
      buildingName: this.tree.ancestorName(raw.locationId, WH_LEVEL.BUILDING),
      siteName: this.tree.ancestorName(raw.locationId, WH_LEVEL.SITE),
      goodsCategoryId: raw.goodsCategoryId ?? null,
      goodsCategoryName:
        this.goodsCategoryOptions().find((option) => option.value === raw.goodsCategoryId)?.label ?? null,
      goodsId: raw.goodsId ?? null,
      keeper: raw.keeper ?? null,
      bookNo: raw.bookNo || (current?.bookNo ?? null),
    };
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  /** Ngày trên ô khóa của trang bìa — trống để hiện placeholder "Tự … khi …" (md). */
  coverDate(value?: string | null): string {
    return formatDate(value, false) || '';
  }

  /** Ngày kiểm tra của một lần ghi — có cả giờ. */
  displayDateTime(value?: string | null): string {
    return formatLogDateTime(value) || '—';
  }

  checkTypeLabel(value?: string | null): string {
    return this.checkTypeOptions().find((option) => option.value === value)?.label ?? (getCheckTypeLabel(value) || '—');
  }

  /** "Hủy ghi chép" ở cột Thao tác: dòng đã lưu, đã ký, chưa hủy, sổ đã lưu. */
  canCancelLog(row: PreservationLog): boolean {
    return !!this.record()?.id && !!row.id && !!row.signed && !row.dirty && !isCancelledLog(row);
  }

  /** Ô của bảng nhật ký (đặc tả 21/10) — logic thuần dùng chung với panel danh sách. */
  readonly logContentBadges = logContentBadges;
  readonly logPassed = logPassed;
  readonly incidentStatusKey = incidentStatusKey;
  readonly incidentScopeKey = incidentScopeKey;

  /** Dòng tóm tắt đối tượng có sự cố (Sổ Vật tư - thiết bị) dưới ô tick "Xử lý sự cố" — md dòng 121; null = không hiện. */
  incidentSummary(row: PreservationLog): string | null {
    return incidentTargetSummary(row, (key, params) => this.translate.instant(key, params));
  }

  /** "Nhập kết quả xử lý sự cố": dòng ĐÃ LƯU có sự cố, chưa hủy, sổ đã lưu (đặc tả 21/10). */
  canHandleIncident(row: PreservationLog): boolean {
    return !!this.record()?.id && !!row.id && !row.dirty && !!row.hasIncident && !isCancelledLog(row);
  }

  /**
   * Mở popup "Nhập kết quả xử lý sự cố" — ghi thẳng lên server rồi chỉ thay ĐÚNG dòng đó trên lưới (giống Hủy ghi chép),
   * giữ các dòng đang sửa dở chưa Lưu sổ.
   */
  handleIncidentRow(row: PreservationLog): void {
    const bookId = this.record()?.id;
    const logId = row.id;
    if (!bookId || !logId) {
      return;
    }
    const book = this.record();
    const data: PreservationIncidentDialogData = {
      log: row,
      // Khối Đối tượng có sự cố / Phụ kiện / Số lượng chỉ có ở sổ Vật tư - thiết bị (So-bao-quan.md 28/10).
      showAccessoryBlock: this.data?.cluster === 'VAT_TU',
      loadAccessories: () => this.service.accessoryOptions(book ?? {}),
      uploadFile: (file) => this.service.uploadIncidentFile(file),
      save: (body) => this.service.saveIncident(bookId, logId, body),
      openFile: (file) => this.fileDownload.open(file.fileId, file.fileName),
    };
    this.dialogService.openDialog(PreservationIncidentDialogComponent, data, { width: '720px' }).subscribe((value) => {
      const saved = value as PreservationLog | null;
      if (saved) {
        this.logs.update((rows) => rows.map((item) => (item.id === logId ? { ...item, ...saved, dirty: false } : item)));
      }
    });
  }

  handleCancelLogRow(row: PreservationLog): void {
    // Mở modal Xem của dòng — nút "Hủy bản ghi" nằm cạnh Đóng (đặc tả), lý do nhập ở popup của modal.
    this.openLogDialog('view', row);
  }

  logRowStatusKey(row: PreservationLog): string {
    return isCancelledLog(row) ? 'qualityPreservationBook.column.logRowCancelled' : 'qualityPreservationBook.column.logRowApproved';
  }

  /**
   * "Ký số" một dòng: dòng ĐÃ LƯU, chưa ký, không có sửa dở (ký lên nội dung trên server) và sổ đang
   * ghi chép được — Dự thảo, hoặc Đã duyệt + Đã mở. Backend chặn cùng điều kiện.
   */
  canSignLog(row: PreservationLog): boolean {
    const record = this.record();
    if (!record?.id || !row.id || row.signed || row.dirty || isCancelledLog(row)) {
      return false;
    }
    return (
      record.approvalStatus === 'DuThao' ||
      (record.approvalStatus === 'DaDuyet' && PRESERVATION_LOG_PERMISSION.canAddLog(record))
    );
  }

  /**
   * "Ký số ngay" (đặc tả dòng 114): đủ kết quả mọi chỉ tiêu mới cho ký → popup Mã PIN → ghi chữ ký,
   * nạp lại lưới để dòng hiện ✓ Đã ký số.
   */
  handleSignLog(row: PreservationLog): void {
    const bookId = this.record()?.id;
    if (!bookId || !row.id) {
      return;
    }
    const missing = (row.items ?? []).filter((item) => item.isPass == null).map((item) => item.criteriaName ?? '');
    if (missing.length) {
      this.toastService.warn(
        this.translate.instant('qualityPreservationBook.message.signIncomplete', { names: missing.join(', ') }),
      );
      return;
    }
    // Popup "Ký số ghi chép" (chỉ Mã PIN, nút "Xác nhận ký") — KHÔNG dùng PinDialog dùng chung vì nó mang tiêu đề
    // "Phê duyệt — Ký số" + nút "Phê duyệt" (tester báo 16/10).
    this.dialogService
      .openDialog(PreservationSignDialogComponent, { mode: 'log' } satisfies PreservationSignDialogData, {
        width: '420px',
      })
      .subscribe((value) => {
        const pin = value as string | null;
        if (!pin) {
          return;
        }
        this.submitting.set(true);
        this.service.signLog(bookId, row.id as number, pin).subscribe({
          next: () => {
            this.submitting.set(false);
            this.toastService.success(this.translate.instant('qualityPreservationBook.message.signLogSuccess'));
            this.loadLogs(bookId);
          },
          // AppInterceptor đã hiện toast lỗi từ backend.
          error: () => this.submitting.set(false),
        });
      });
  }

  displayText(value?: string | null): string {
    return (value ?? '').trim() || '—';
  }

  displayNumber(value?: number | null): string {
    return value == null ? '—' : formatNumber(value);
  }

  logKey(index: number, row: PreservationLog): string {
    return `${row?.id ?? 'new'}-${index}`;
  }

  // ----- Thanh công cụ --------------------------------------------------------------------------

  /**
   * Nút Hủy (So-bao-quan.md dòng 132; tester TC_QLCL_STDBQ_0110): Thêm mới → làm mới form Thêm mới (không lưu, vẫn ở màn
   * Thêm mới); Chỉnh sửa → về màn Xem với dữ liệu đã lưu (không lưu). Quay về danh sách là việc của nút «.
   */
  handleCancel(): void {
    this.formError.set(null);
    this.contractCleared.set(false);
    this.uomFromContract = false;
    this.keeperMissing.set(false);
    this.form.reset(
      {
        bookNo: '',
        contractKey: null,
        locationId: null,
        keeper: '',
        goodsCategoryId: null,
        goodsId: null,
        qty: null,
        uom: '',
        importFromDate: null,
        importToDate: null,
        preservationMethod: '',
      },
      { emitEvent: false },
    );
    this.contractLine.set(null);
    this.locationNode.set(null);
    this.loadedGoods.set({ categoryId: null, options: [] });
    const saved = this.isEdit() ? this.record() : this.data?.editData;
    this.applyInitialData(saved);
    if (this.isEdit()) {
      this.mode.set('view');
    }
    this.applyModeToForm();
  }

  /**
   * Nút quay lại («): đang Thêm mới/Sửa mà còn thay đổi chưa lưu thì hỏi "Dữ liệu chưa được lưu. Bạn có chắc chắn muốn rời
   * khỏi không?" [Ở lại]/[Rời khỏi] (tester 16/10 — trước đây thoát thẳng, mất dữ liệu vừa nhập). Màn Xem hoặc chưa đổi gì
   * thì về danh sách luôn, không hỏi.
   */
  handleBack(): void {
    if (this.isView() || !this.hasUnsavedChanges()) {
      this.cancelled.emit();
      return;
    }
    this.feedback.confirm({
      titleKey: 'common.discardTitle',
      descriptionKey: 'qualityPreservationBook.message.leaveConfirm',
      btnCancelLabel: 'qualityPreservationBook.action.stay',
      btnConfirmLabel: 'qualityPreservationBook.action.leave',
      onConfirm: () => this.cancelled.emit(),
    });
  }

  /** Bìa đã sửa mà chưa Lưu (ghi chép không thêm/sửa ở Thêm mới / Sửa — chỉ thêm ở màn Xem của sổ Đã mở). */
  private hasUnsavedChanges(): boolean {
    return this.form.dirty;
  }

  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
  }

  handleRequestDelete(): void {
    this.deleteRequested.emit();
  }

  handleRequestApprove(): void {
    const current = this.record();
    if (current?.id) {
      this.approveRequested.emit(current);
    }
  }

  handleRequestReject(): void {
    const current = this.record();
    if (current?.id) {
      this.rejectRequested.emit(current);
    }
  }

  /** Nút "Đóng sổ" ở toolbar màn Xem — facade hỏi xác nhận rồi gọi API. */
  handleRequestClose(): void {
    const current = this.record();
    if (current?.id && this.canCloseBook()) {
      this.closeRequested.emit(current);
    }
  }

  /** Nút "Mở lại sổ" ở toolbar màn Xem. */
  handleRequestReopen(): void {
    const current = this.record();
    if (current?.id && this.canReopenBook()) {
      this.reopenRequested.emit(current);
    }
  }

  /** Nút "Gửi duyệt" ở chế độ Xem — bản ghi đã lưu nên gửi thẳng. */
  handleRequestSubmit(): void {
    const current = this.record();
    if (current?.id) {
      this.submitRequested.emit(current);
    }
  }

  /**
   * Nút "Xem văn bản". Màn Xem: văn bản của sổ đã lưu. Thêm mới / Chỉnh sửa (So-bao-quan.md dòng 129; tester
   * TC_QLCL_STDBQ_0145/0146): mở NGAY popup Xem trước theo dữ liệu đang có trên form — không validate, không tự Lưu; form
   * trống vẫn xem được (ô trống in "……").
   */
  handlePreview(): void {
    if (this.isView()) {
      const current = this.record();
      if (current?.id) {
        this.previewRequested.emit(current);
      }
      return;
    }
    this.draftPreviewRequested.emit(this.buildPayload());
  }

  /** Lưu (So-bao-quan.md dòng 131): validate → lưu Dự thảo → chuyển sang màn Xem chi tiết của sổ vừa lưu. */
  handleSave(): void {
    // Chốt chế độ TRƯỚC khi lưu: lưu xong `record` đã có id nên `isEdit()` luôn đúng.
    const savedMode = this.isEdit() ? 'edit' : 'add';
    this.persist((record) => {
      // Sửa sổ đã có: trang KHÔNG dựng lại (cùng id) nên tự chuyển sang Xem; Thêm mới thì trang dựng lại theo id mới.
      this.mode.set('view');
      this.applyModeToForm();
      this.saved.emit({ record, savedMode });
    });
  }

  /** "Lưu và gửi duyệt" — lưu xong mở popup "Hình thức gửi duyệt". */
  handleSaveAndSubmit(): void {
    this.persist((record) => this.submitRequested.emit(record));
  }

  /**
   * Lưu trang bìa: validate trước (mọi ô lỗi báo đỏ cùng lúc dưới từng ô), rồi gọi API lưu. Ghi chép không đi cùng lần lưu
   * này — chỉ thêm được ở màn Xem của sổ Đã mở.
   */
  private persist(done: (record: PreservationBook) => void): void {
    if (this.isView()) {
      return;
    }
    // So-bao-quan.md dòng 134: lỗi hiện ở dải thông báo đầu form, dừng ở lỗi đầu tiên (user chốt lại 28/10 theo md).
    const fieldError = this.firstFieldError();
    this.formError.set(fieldError);
    if (fieldError) {
      this.scrollToFormError();
      return;
    }

    const payload = this.buildPayload();
    this.submitting.set(true);
    this.service.save(payload).subscribe({
      next: (record) => {
        this.record.set(record);
        // Hiện ngay Số sổ backend vừa sinh và Đơn vị tính backend tự điền theo mặt hàng khi ô để trống.
        this.form.patchValue({ bookNo: record.bookNo ?? '', uom: record.uom ?? '' }, { emitEvent: false });
        // Bìa đã nằm trên server — bấm « sau đó không phải "thay đổi chưa lưu".
        this.form.markAsPristine();
        this.submitting.set(false);
        done(record);
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        this.showSaveError(error);
      },
    });
  }

  /** Bìa sổ theo dữ liệu đang có trên form — dùng cho Lưu và cho Xem văn bản (không validate). */
  private buildPayload(): PreservationBookRequest {
    const raw = this.form.getRawValue();
    return {
      ...this.record(),
      id: this.record()?.id,
      bookNo: raw.bookNo || null,
      // Số QĐ nhập chỉ còn ở sổ lập trước 14/10 — gửi lại nguyên giá trị đã lưu (backend giữ khi không gửi).
      decisionNo: this.record()?.decisionNo ?? null,
      contractNo: this.contractLine()?.contractNo ?? this.record()?.contractNo ?? null,
      // Chỉ nút LÁ được lưu; Điểm kho, Kho (và Ngăn nếu lá là Lô) suy ngược qua PARENT_ID khi đọc lại.
      warehouseId: this.leafWarehouseId(),
      keeper: raw.keeper ?? null,
      goodsCategoryId: raw.goodsCategoryId ?? null,
      goodsId: raw.goodsId ?? null,
      qty: raw.qty ?? null,
      uom: raw.uom ?? null,
      importFromDate: toApiDate(raw.importFromDate),
      importToDate: toApiDate(raw.importToDate),
      preservationMethod: raw.preservationMethod ?? null,
    };
  }

  /**
   * Lỗi ĐẦU TIÊN theo thứ tự validate của md (dòng 134-140): Đơn vị / vị trí lưu kho → Số hợp đồng → Loại hàng → Tên hàng →
   * Số lượng → Họ và tên thủ kho; sau đó số lượng phải > 0 và khoảng Thời gian nhập không được ngược. Không lỗi trả null.
   */
  private firstFieldError(): string | null {
    const raw = this.form.getRawValue();
    const checks: [boolean, string][] = [
      [raw.locationId == null, 'qualityPreservationBook.validate.location'],
      [isBlank(raw.contractKey), 'qualityPreservationBook.validate.contract'],
      [raw.goodsCategoryId == null, 'qualityPreservationBook.validate.goodsCategory'],
      [raw.goodsId == null, 'qualityPreservationBook.validate.goodsName'],
      [isBlank(raw.qty), 'qualityPreservationBook.validate.qty'],
      [isBlank(raw.keeper), 'qualityPreservationBook.validate.keeper'],
      [this.form.controls.qty.hasError('positive'), 'qualityPreservationBook.message.qtyPositive'],
      [isReversedPeriod(raw.importFromDate, raw.importToDate), 'qualityPreservationBook.message.importPeriodInvalid'],
    ];
    const failed = checks.find(([hasError]) => hasError);
    return failed ? this.translate.instant(failed[1]) : null;
  }

  /** Đưa dải lỗi đầu form vào tầm nhìn — form dài, người dùng có thể đang ở cuối trang khi bấm Lưu. */
  private scrollToFormError(): void {
    setTimeout(() =>
      document.querySelector('.preservation-book-form__alert')?.scrollIntoView({ behavior: 'smooth', block: 'center' }),
    );
  }

  /**
   * Backend từ chối lưu: hiện nguyên văn câu của backend trong dải đầu form. Request lưu bìa tắt toast toàn cục
   * (`SKIP_ERROR_TOAST`) nên lỗi tới đây là `SilentHttpError`; lỗi khác (vd 401 để interceptor làm mới token) giữ đường cũ.
   * Không có nội dung (mất mạng…) thì dùng câu chung thay vì để dải trống.
   */
  private showSaveError(error: unknown): void {
    if (!(error instanceof SilentHttpError)) {
      return;
    }
    const body = error.response.error as { message?: unknown } | string | null | undefined;
    const message = typeof body === 'string' ? body : body?.message;
    this.formError.set(
      typeof message === 'string' && message.trim()
        ? message.trim()
        : this.translate.instant('qualityPreservationBook.message.saveFailed'),
    );
  }
}

/** Khoảng ngày bị NGƯỢC: có đủ hai đầu và "đến ngày" đứng trước "từ ngày" (cùng ngày thì hợp lệ). */
export function isReversedPeriod(from?: Date | null, to?: Date | null): boolean {
  if (!from || !to) {
    return false;
  }
  const day = (value: Date): number => new Date(value.getFullYear(), value.getMonth(), value.getDate()).getTime();
  return day(to) < day(from);
}

/** Ô coi như TRỐNG khi null/undefined hoặc chuỗi chỉ có khoảng trắng. */
function isCancelledLog(row: PreservationLog): boolean {
  return row.status === 'DA_HUY' || !!row.cancelledAt;
}

function isBlank(value: unknown): boolean {
  return value == null || (typeof value === 'string' && !value.trim());
}

/**
 * Gạo / Thóc theo tên Loại hàng, thiếu thì theo đầu Tên hàng ("Gạo tẻ …", "Thóc tẻ …") — danh mục loại hàng trên DEV chỉ có
 * "Lương thực" nên phải đọc cả tên hàng. Không xác định được trả null (Tỷ lệ tấm + Mùa vụ ẩn).
 */
export function preservationGoodsKind(categoryName?: string | null, goodsName?: string | null): 'GAO' | 'THOC' | null {
  for (const text of [categoryName, goodsName]) {
    const key = stripVietnameseAccents((text ?? '').trim()).toLowerCase();
    if (key.startsWith('gao')) {
      return 'GAO';
    }
    if (key.startsWith('thoc')) {
      return 'THOC';
    }
  }
  return null;
}

/**
 * Sổ đã lưu mà dòng hợp đồng của nó không còn trong danh sách (hợp đồng bị hủy/đồng bộ đổi…) thì vẫn thêm
 * một lựa chọn mang đúng số HĐ đã lưu — không để ô trống khi mở lại sổ. Sổ cũ lập theo QĐ (chưa có Số HĐ) thì để
 * ô trống cho người dùng chọn hợp đồng.
 */
export function withSavedContract(
  options: PreservationContractOption[],
  record?: PreservationBook | null,
): PreservationContractOption[] {
  const contractNo = (record?.contractNo ?? '').trim();
  if (!contractNo) {
    return options;
  }
  const key = contractOptionKey(contractNo, record?.goodsId);
  if (matchContractLine(options, key)) {
    return options;
  }
  const goodsName = (record?.goodsName ?? '').trim();
  return [
    {
      key,
      label: goodsName ? `${contractNo} · ${goodsName}` : contractNo,
      contractNo,
      goodsCategoryId: record?.goodsCategoryId ?? null,
      goodsCategoryName: record?.goodsCategoryName ?? null,
      goodsId: record?.goodsId ?? null,
      goodsName: goodsName || null,
      manufactureYear: record?.manufactureYear ?? null,
      origin: record?.origin ?? null,
      cropSeason: record?.cropSeason ?? null,
    },
    ...options,
  ];
}

/**
 * Loại hàng của dòng hợp đồng chưa nằm trong danh sách chọn (loại đã hết hiệu lực, hoặc ngoài trang đầu của danh mục)
 * thì thêm một lựa chọn mang đúng tên loại — nếu không ô Loại hàng hiện TRỐNG dù hợp đồng đã gắn loại hàng (tester
 * 16/10). Thiếu tên loại thì không dựng được nhãn nên giữ nguyên danh sách.
 */
export function withContractCategory(
  options: QualityOption<number>[],
  line?: PreservationContractOption | null,
): QualityOption<number>[] {
  const id = line?.goodsCategoryId;
  const name = (line?.goodsCategoryName ?? '').trim();
  if (id == null || !name || options.some((option) => option.value === id)) {
    return options;
  }
  return [...options, { value: id, label: name }];
}

/**
 * Tên hàng của dòng hợp đồng chưa nằm trong danh sách chọn của loại hàng (mặt hàng hết hiệu lực…) thì thêm một lựa chọn
 * mang tên trên hợp đồng — cùng lý do như {@link withContractCategory}: không thì ô Tên hàng hiện "No results found". CHỈ
 * thêm khi danh sách đang nạp là của đúng loại hàng của dòng (người dùng đã tự đổi sang loại khác thì không thêm).
 */
export function withContractGoods(
  options: QualityOption<number>[],
  line: PreservationContractOption | null | undefined,
  goodsCategoryId: number | null | undefined,
): QualityOption<number>[] {
  const id = line?.goodsId;
  const name = (line?.goodsName ?? '').trim();
  if (
    id == null ||
    !name ||
    line?.goodsCategoryId !== goodsCategoryId ||
    options.some((option) => option.value === id)
  ) {
    return options;
  }
  return [...options, { value: id, label: name }];
}
