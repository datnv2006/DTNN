import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, type OnInit, signal, viewChild } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { CmmButtonComponent, CmmSelectComponent } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import {
  type DynamicDocumentSavedEvent,
  DynamicDocumentWorkspaceComponent,
} from '@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  DOC_TYPE_CODE_BY_NHAP_XUAT,
  GOODS_CATEGORY_ATTR_KEY,
  MENU_CODE_BY_NHAP_XUAT,
  type NhapXuat,
} from '../../constants/document-management.const';
import { DocumentManagementFacade } from '../../document-management.facade';
import type { DocumentManagementDetailMode } from '../../dto/document-management.dto';
import { withCurrentOption } from '../../utils/document-management.util';
import { NHAP_XUAT_ITEMS, translatedOptions } from '../../utils/document-management-options.util';

const LIST_URL = '/document-management';

/**
 * **Thêm mới / Sửa / Xem văn bản** — 3 ô cố định phía trên (Nhập/Xuất · Loại hàng · Hình thức) + form chứng từ động bên
 * dưới (`DynamicDocumentWorkspaceComponent` nhúng). Mọi thứ còn lại (trường, lưới, kiểm tra, nút Lưu / Xem văn bản /
 * Gửi duyệt) do form động đảm nhiệm — trang này chỉ cấp ngữ cảnh:
 *
 * - Nhập → `QDNH`, Xuất → `QDXH` (mặc định Nhập như prototype); đổi chiều dựng lại form.
 * - Loại hàng + Hình thức + mã menu theo chiều → server tra quy trình lúc tạo; Loại hàng còn được ghi vào DOC_ATTR.
 * - Sửa / Xem: loại chứng từ lấy từ bản ghi, cả 3 ô bị khoá (quy trình đã ghim lúc tạo).
 *
 * Bố cục dùng cùng lớp tiện ích với form động (nền, viền, `px`/`py`) để đường nối giữa thanh 3 ô và form không lộ.
 */
@Component({
  selector: 'app-document-management-detail',
  standalone: true,
  imports: [CmmButtonComponent, CmmSelectComponent, DynamicDocumentWorkspaceComponent, TranslatePipe],
  templateUrl: './document-management-detail.component.html',
  styleUrl: './document-management-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocumentManagementDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly dynamicService = inject(DocumentDynamicService);
  readonly facade = inject(DocumentManagementFacade);

  private readonly workspace = viewChild(DynamicDocumentWorkspaceComponent);

  readonly mode = signal<DocumentManagementDetailMode>('add');
  /** Giá trị 3 ô (điều khiển của người dùng). */
  readonly nx = signal<NhapXuat>('nhap');
  readonly loaiHang = signal<string | null>(null);
  readonly hinhThuc = signal<string | null>(null);
  /** Chiều mà form động đang hiển thị — khác `nx` trong lúc chờ xác nhận bỏ dữ liệu đã nhập khi đổi chiều. */
  readonly formNx = signal<NhapXuat>('nhap');
  /** Mã chứng từ của bản ghi đang sửa/xem; trống khi lập mới. */
  private readonly recordDocType = signal<string | null>(null);
  /** Id bản ghi từ route (Sửa/Xem). */
  readonly routeId = signal<number | null>(null);
  /** Id bản ghi vừa lưu ở màn Thêm mới — từ lúc này 3 ô bị khoá. */
  private readonly savedId = signal<number | null>(null);
  /** Sửa/Xem phải đợi nạp bản ghi (biết loại chứng từ, 3 giá trị) rồi mới dựng form. */
  readonly ready = signal(true);

  readonly nhapXuatOptions = translatedOptions(this.translate, NHAP_XUAT_ITEMS);
  readonly loaiHangOptions = computed(() => withCurrentOption(this.facade.loaiHangOptions(), this.loaiHang()));
  readonly hinhThucOptions = computed(() =>
    withCurrentOption(this.facade.hinhThucOptions(this.nx(), this.loaiHang()), this.hinhThuc()),
  );

  readonly locked = computed(() => this.mode() !== 'add' || this.savedId() !== null);
  readonly titleKey = computed(
    () =>
      ({
        add: 'documentManagement.form.addTitle',
        edit: 'documentManagement.form.editTitle',
        view: 'documentManagement.form.viewTitle',
      })[this.mode()],
  );

  readonly direction = computed<'import' | 'export'>(() => (this.formNx() === 'nhap' ? 'import' : 'export'));
  readonly docCode = computed(() => this.recordDocType() ?? DOC_TYPE_CODE_BY_NHAP_XUAT[this.formNx()]);
  readonly menuCode = computed(() => MENU_CODE_BY_NHAP_XUAT[this.formNx()]);
  /** Dựng lại component form động khi đổi chứng từ (`docCode` chỉ được đọc lúc khởi tạo). */
  readonly formKey = computed(() => `${this.docCode()}|${this.routeId() ?? 'new'}`);
  readonly workspaceMode = computed<'view' | 'edit' | null>(() => (this.mode() === 'view' ? 'view' : null));

  /** Cùng luật bắt buộc của md: Loại hàng + Hình thức không được trống (Nhập/Xuất luôn có giá trị). */
  readonly saveGuard = (): string | null =>
    this.loaiHang() && this.hinhThuc() ? null : this.translate.instant('documentManagement.message.invalid');

  ngOnInit(): void {
    this.facade.loadOptions();
    this.mode.set((this.route.snapshot.data['mode'] as DocumentManagementDetailMode | undefined) ?? 'add');
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (this.mode() !== 'add' && id > 0) {
      this.routeId.set(id);
      this.ready.set(false);
      this.loadRecord(id);
    }
  }

  /** Sửa/Xem: lấy loại chứng từ + Nhập/Xuất + Loại hàng + Hình thức từ bản ghi, khoá 3 ô rồi mới dựng form. */
  private loadRecord(id: number): void {
    this.dynamicService.getMinutesById(id).subscribe({
      next: (rec) => {
        const nx: NhapXuat = rec.direction === 'EXPORT' ? 'xuat' : 'nhap';
        this.nx.set(nx);
        this.formNx.set(nx);
        this.recordDocType.set(rec.docTypeCode ?? null);
        this.hinhThuc.set(rec.method ?? null);
        this.loaiHang.set(rec.attrs?.[GOODS_CATEGORY_ATTR_KEY] ?? null);
        this.ready.set(true);
      },
      error: () => this.router.navigate([LIST_URL]),
    });
  }

  onNhapXuatChange(next: NhapXuat | null): void {
    if (!next || next === this.nx() || this.locked()) {
      return;
    }
    const previous = this.nx();
    this.nx.set(next);
    const apply = (): void => {
      this.dropInvalidHinhThuc();
      this.formNx.set(next);
    };
    if (this.workspace()?.hasUnsavedChanges()) {
      this.feedback.confirmDiscardChanges(apply, () => this.nx.set(previous));
      return;
    }
    apply();
  }

  onLoaiHangChange(next: string | null): void {
    if (this.locked()) {
      return;
    }
    this.loaiHang.set(next || null);
    this.dropInvalidHinhThuc();
  }

  onHinhThucChange(next: string | null): void {
    if (!this.locked()) {
      this.hinhThuc.set(next || null);
    }
  }

  /** Hình thức không còn trong bộ của Nhập/Xuất + Loại hàng vừa chọn thì bỏ chọn. Danh sách rỗng (chưa nạp) thì giữ. */
  private dropInvalidHinhThuc(): void {
    const current = this.hinhThuc();
    const options = this.facade.hinhThucOptions(this.nx(), this.loaiHang());
    if (current && options.length && !options.some((o) => o.value === current)) {
      this.hinhThuc.set(null);
    }
  }

  /** Lưu thành công ở màn Thêm mới: khoá 3 ô, đổi URL host sang bản ghi vừa tạo (F5 không mất), không dựng lại form. */
  onSaved(event: DynamicDocumentSavedEvent): void {
    this.savedId.set(event.docHeaderId);
    this.mode.set(event.viewMode ? 'view' : 'edit');
    this.location.replaceState(`${LIST_URL}/${event.docHeaderId}${event.viewMode ? '' : '/edit'}`);
  }

  goBack(): void {
    const back = (): void => {
      this.router.navigate([LIST_URL]);
    };
    if (this.mode() !== 'view' && this.workspace()?.hasUnsavedChanges()) {
      this.feedback.confirmDiscardChanges(back);
      return;
    }
    back();
  }
}
