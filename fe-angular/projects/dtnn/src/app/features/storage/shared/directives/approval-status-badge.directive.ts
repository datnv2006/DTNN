import {
  Directive,
  ElementRef,
  inject,
  Input,
  type OnChanges,
  Renderer2,
  RendererStyleFlags2,
  type SimpleChanges,
} from '@angular/core';
import { StatusBadgeDirective } from '@cdtnn-core/ui';

interface ApprovalTone {
  fg: string;
  bg: string;
  border: string;
}

/**
 * Mỗi sắc thái có 3 biến `-fg` / `-bg` / `-border` đúng tên token của quy ước (`gpcp-tokens.css`); giá trị sau dấu phẩy là
 * mã màu BA chốt, dùng khi chưa có token nào được khai ở trang.
 */
const tone = (name: string, fg: string, bg: string, border: string): ApprovalTone => ({
  fg: `var(--gpcp-status-${name}-fg, ${fg})`,
  bg: `var(--gpcp-status-${name}-bg, ${bg})`,
  border: `var(--gpcp-status-${name}-border, ${border})`,
});

const DRAFT = tone('draft', '#F89521', '#FFF3E6', '#FDD5A8');
const PENDING = tone('pending', '#0A84FF', '#ECF6FF', '#C7D7F9');
const APPROVED = tone('approved', '#66AE45', '#EAF6E4', '#A8E8B5');
const REJECTED = tone('rejected', '#ED1B2F', '#FFF4F7', '#FED7DF');
const CANCELED = tone('canceled', '#6F767E', '#F3F4F5', '#E8E9EA');

/**
 * Bảng màu DUY NHẤT của 5 nhãn duyệt — `docs/chung/quy-tac-chung.md` (§Badge trạng thái) và `component-docs-dtnn_v21.html`
 * (§Tag → "Badge trạng thái — quy ước màu"). `ChoKy` / `DaKy` là nhãn riêng của chứng từ chất lượng: quy ước cho phép
 * nghiệp vụ nhiều cấp quy nhãn hiển thị về 1 trong 5, nên dùng cùng màu Chờ duyệt / Đã duyệt.
 */
const APPROVAL_TONES: Readonly<Record<string, ApprovalTone>> = {
  DuThao: DRAFT,
  ChoDuyet: PENDING,
  ChoKy: PENDING,
  DaDuyet: APPROVED,
  DaKy: APPROVED,
  TuChoi: REJECTED,
  DaHuy: CANCELED,
};

/**
 * Badge trạng thái duyệt: nhận MÃ trạng thái (`DuThao`, `ChoDuyet`, `DaDuyet`, `TuChoi`, `DaHuy`) thay cho `StatusType`
 * — `cmmStatusBadge` chỉ có 4 loại màu nên không biểu diễn được bộ 5 nhãn của BA (Dự thảo cam, Đã hủy xám).
 *
 * KẾ THỪA `StatusBadgeDirective` của `@cdtnn-core/ui` chứ không viết lại: khung badge (inline-flex, đệm, bo góc, cỡ chữ,
 * chấm tròn theo theme `dtnn_v1`) vẫn do thư viện vẽ — đổi theme là badge này đổi theo. Chỉ ghi đè 3 màu chữ / nền / viền
 * và màu chấm. Thư viện không bị sửa, cũng không thêm gì vào `app/components` dùng chung toàn app — directive nằm trong
 * `features/storage/shared`, dùng cho Thẻ kho và Thẻ kiểm kê.
 *
 * Dùng: `<span dtnnApprovalBadge [approvalStatus]="row.approvalStatus" [statusText]="label"></span>`.
 * Mã lạ / rỗng: giữ nguyên màu xám trung tính của thư viện (`disabled`), không đoán màu.
 */
@Directive({
  selector: '[dtnnApprovalBadge]',
  standalone: true,
})
export class ApprovalStatusBadgeDirective extends StatusBadgeDirective implements OnChanges {
  @Input({ required: true }) approvalStatus: string | null | undefined;

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly styler = inject(Renderer2);
  private rendered = false;

  constructor() {
    super(inject(ElementRef), inject(Renderer2));
  }

  override ngOnInit(): void {
    this.render();
    this.rendered = true;
  }

  /**
   * Lớp cha chỉ vẽ MỘT lần ở `ngOnInit`. Trang chi tiết giữ nguyên một badge khi trạng thái đổi (Gửi duyệt, Phê duyệt…),
   * nên phải vẽ lại khi `approvalStatus` / `statusText` đổi — lần đầu đã có `ngOnInit` lo.
   */
  ngOnChanges(_changes: SimpleChanges): void {
    if (this.rendered) {
      this.render();
    }
  }

  private render(): void {
    // Nền cho mã lạ: xám trung tính của thư viện. Lớp cha vẽ khung + chữ nhãn, phần dưới chỉ đổi màu.
    this.status = 'disabled';
    super.ngOnInit();

    // Prototype `.status-badge`: viên thuốc (999px). Theme `dtnn_v1` chỉ bo 4px (`--cdtnn-status-badge-radius`), nên ghi đè
    // ở đây — trên host của directive này — thay vì sửa biến theme / thư viện dùng chung.
    this.styler.setStyle(this.host.nativeElement, 'border-radius', '999px');

    const palette = this.approvalStatus ? APPROVAL_TONES[this.approvalStatus] : undefined;
    if (!palette) {
      return;
    }
    const el = this.host.nativeElement;
    this.styler.setStyle(el, 'color', palette.fg);
    this.styler.setStyle(el, 'background-color', palette.bg);
    this.styler.setStyle(el, 'border', `1px solid ${palette.border}`);
    this.styler.setStyle(el, '--cdtnn-status-dot', palette.fg, RendererStyleFlags2.DashCase);
  }
}
