import { computed, Injectable, inject, signal } from '@angular/core';
import { ProcessMenuService } from '@core/services/process-menu.service';
import {
  type ProcessDirection,
  type ProcessGroupOption,
  type ProcessOption,
  ProcessOptionService,
} from '@core/services/process-option.service';
import type { MenuItem, MenuItemProcess } from '@features/menu-item/dto/menu-item.dto';
import { forkJoin, of, switchMap } from 'rxjs';

import type { ProcessStepDoc } from '../dto/document-dynamic.dto';
import {
  activeProcs,
  type DocumentDirection,
  findProc,
  flattenStepDocs,
  matchGroupPreset,
  pickDefault,
  sortMethodsByProcs,
} from '../utils/menu-process-context.util';
import { DocumentDynamicService } from './document-dynamic.service';

/** Lựa chọn mang từ màn danh sách sang màn lập/sửa chứng từ (query `?goods=&method=`). */
export interface ProcessContextPreset {
  goods?: string | null;
  method?: string | null;
}

/**
 * Ngữ cảnh của 1 lá menu động — dùng CHUNG cho màn danh sách và màn lập/sửa chứng từ, mỗi màn một
 * instance (`providers: [ProcessContextStore]`):
 *
 * `MENU_CODE` → chiều (`AP_DOMAIN` `MODULE_CODE`) → Loại hàng/nhóm (`{MENU_CODE}_CATEGORY_CODE`) → Hình thức
 * (`{MENU_CODE}_METHOD_{mã nhóm}`) → tổ hợp `MENU_ITEM_PROCESS` → `PROCESS_KEY` → các bước có `docType`.
 * Trục nào chưa khai TYPE thì ô chọn ẩn và trục = `null` (khớp dòng `MENU_ITEM_PROCESS` khai NULL).
 *
 * Mọi lời gọi bất đồng bộ đều kiểm "lựa chọn còn nguyên không" trước khi ghi — người dùng đổi nhanh
 * thì kết quả về muộn của lựa chọn cũ bị bỏ, không đè lên lựa chọn mới.
 */
@Injectable()
export class ProcessContextStore {
  private readonly processMenuService = inject(ProcessMenuService);
  private readonly processOptionService = inject(ProcessOptionService);
  private readonly documentDynamicService = inject(DocumentDynamicService);

  /** Mã menu đang nạp — mốc để bỏ kết quả về muộn của mã cũ. */
  private menuCode: string | null = null;
  /** Mốc của lần `init` gần nhất — bỏ kết quả về muộn của lần nạp trước (kể cả A→B→A cùng mã menu). */
  private initSeq = 0;

  readonly menuItem = signal<MenuItem | null>(null);
  readonly procs = computed<MenuItemProcess[]>(() => activeProcs(this.menuItem()?.procs));
  /** Chiều theo `AP_DOMAIN` `MODULE_CODE` của phân hệ mục menu; `null` = không phải nhập/xuất hoặc chưa nạp. */
  private readonly moduleDirection = signal<ProcessDirection | null>(null);
  readonly direction = computed<DocumentDirection | null>(() => {
    const dir = this.moduleDirection();
    return dir ? (dir.toLowerCase() as DocumentDirection) : null;
  });

  readonly goodsOptions = signal<ProcessGroupOption[]>([]);
  readonly methodOptions = signal<ProcessOption[]>([]);
  /** Ô Loại hàng / Hình thức chỉ hiện khi có lựa chọn (TYPE đã khai). */
  readonly showGoods = computed(() => this.goodsOptions().length > 0);
  readonly showMethod = computed(() => this.methodOptions().length > 0);
  /** Chú giải hover theo mã hình thức = `AP_DOMAIN.DESCRIPTION` của chính hình thức đó; không có thì không có chú giải. */
  readonly methodHints = computed((): Record<string, string> => {
    const hints: Record<string, string> = {};
    for (const m of this.methodOptions()) {
      if (m.hint) {
        hints[m.value] = m.hint;
      }
    }
    return hints;
  });
  /** Mã nhóm hàng đang chọn (`{MENU_CODE}_CATEGORY_CODE`.CODE). */
  readonly selectedGoods = signal<string | null>(null);
  /** Các mã `GOODS_CATEGORY` của nhóm đang chọn (`AP_DOMAIN.VALUE`) — ngữ cảnh `CATEGORY_CODES` cho biểu thức/SQL nguồn. */
  readonly selectedCategoryCodes = computed<string[]>(
    () => this.goodsOptions().find((g) => g.value === this.selectedGoods())?.categoryCodes ?? [],
  );
  readonly selectedMethod = signal<string | null>(null);
  /** Tổ hợp khớp cặp đang chọn — nguồn `processKey`, và là thứ gửi kèm khi lưu chứng từ. */
  readonly selectedProc = signal<MenuItemProcess | null>(null);
  /** Bước có chứng từ của quy trình đang chọn. `null` = KHÔNG lọc (chưa có BPMN / BPMN chưa khai docType). */
  readonly stepDocs = signal<ProcessStepDoc[] | null>(null);
  readonly warning = signal<string | null>(null);
  readonly title = computed(() => this.selectedProc()?.label || this.menuItem()?.label || '');

  /** Nạp ngữ cảnh 1 lá menu. `preset` = lựa chọn mang theo từ màn trước; không khớp danh mục thì bỏ qua. */
  init(menuCode: string, preset: ProcessContextPreset = {}): void {
    const seq = ++this.initSeq;
    this.menuCode = menuCode;
    this.menuItem.set(null);
    this.moduleDirection.set(null);
    this.goodsOptions.set([]);
    this.selectedGoods.set(null);
    this.selectedMethod.set(null);
    this.methodOptions.set([]);
    this.selectedProc.set(null);
    this.stepDocs.set(null);
    this.warning.set(null);
    this.processMenuService
      .load()
      .pipe(
        switchMap(() => {
          const item = this.processMenuService.findByCode(menuCode);
          return forkJoin({
            direction: item ? this.processOptionService.moduleDirection(item.moduleCode) : of(null),
            // mã menu không có trong cây ⇒ không tra AP_DOMAIN theo một mã lạ lấy từ URL
            groups: item ? this.processOptionService.goodsGroups(menuCode) : of([]),
          });
        }),
      )
      .subscribe(({ direction, groups }) => {
        if (seq !== this.initSeq) {
          return;
        }
        const item = this.processMenuService.findByCode(menuCode);
        this.menuItem.set(item);
        this.moduleDirection.set(direction);
        this.goodsOptions.set(groups);

        if (!item) {
          this.warning.set(`Không tìm thấy mục menu ${menuCode} (hoặc mục đang ẩn).`);
          return;
        }
        const hasProcess = (code: string): boolean => this.procs().some((p) => p.categoryCode === code);
        this.selectGoods(matchGroupPreset(groups, preset.goods) ?? pickDefault(groups, hasProcess), preset.method);
      });
  }

  /**
   * Đổi loại hàng ⇒ nạp bộ hình thức của nhóm đó, xếp theo SORT_ORDER của tổ hợp ⇒ chọn hình thức (ưu tiên `presetMethod`,
   * rồi hình thức đầu tiên có quy trình — mở menu nhập là Lương thực — Nhập theo kế hoạch, md §2.2).
   */
  selectGoods(groupCode: string | null, presetMethod?: string | null): void {
    this.selectedGoods.set(groupCode);
    this.methodOptions.set([]);
    const seq = this.initSeq;
    this.processOptionService.methodOptions(this.menuCode, groupCode).subscribe((rows) => {
      // kết quả về muộn của menu trước (cùng mã nhóm) hoặc của nhóm trước thì bỏ
      if (seq !== this.initSeq || this.selectedGoods() !== groupCode) {
        return;
      }
      const methods = sortMethodsByProcs(rows, this.procs(), groupCode);
      this.methodOptions.set(methods);
      const preset = methods.some((m) => m.value === presetMethod) ? (presetMethod as string) : null;
      this.selectMethod(preset ?? pickDefault(methods, (m) => !!findProc(this.procs(), groupCode, m)));
    });
  }

  selectMethod(method: string | null): void {
    this.selectedMethod.set(method);
    const proc = findProc(this.procs(), this.selectedGoods(), method);
    this.selectedProc.set(proc);
    this.stepDocs.set(null);
    if (!proc) {
      this.warning.set(this.unmappedWarning());
      return;
    }
    const key = proc.processKey;
    this.warning.set(null);
    this.documentDynamicService.getFlowDefinition(key).subscribe((def) => {
      if (this.selectedProc()?.processKey !== key) {
        return;
      }
      const steps = def ? flattenStepDocs(def.rootNodes) : [];
      if (!def) {
        this.warning.set(`Quy trình ${key} chưa được deploy (chưa vẽ BPMN).`);
      } else if (!steps.length) {
        this.warning.set(`Quy trình ${key} chưa khai "Loại chứng từ" cho bước nào.`);
      } else {
        this.stepDocs.set(steps);
      }
    });
  }

  /** Vì sao cặp đang chọn chưa ra quy trình — nói rõ thiếu ở BẢNG/TYPE nào để người cấu hình sửa đúng chỗ. */
  private unmappedWarning(): string {
    const goods = this.selectedGoods();
    const menu = this.menuItem()?.code ?? this.menuCode;
    if (!goods) {
      return this.goodsOptions().length
        ? 'Chưa chọn loại hàng.'
        : `Tổ hợp mặc định (không loại hàng, không hình thức) chưa map quy trình ở mục menu ${menu} (Quản lý menu); ` +
            `Tham số dùng chung cũng chưa có loại ${menu}_CATEGORY_CODE.`;
    }
    if (!this.selectedMethod()) {
      return `Loại hàng ${goods} chưa khai hình thức: Tham số dùng chung chưa có loại ${menu}_METHOD_${goods}.`;
    }
    return `Tổ hợp ${goods} × ${this.selectedMethod()} chưa map quy trình ở mục menu ${menu} (Quản lý menu).`;
  }
}
