import { Injectable, inject, signal } from '@angular/core';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';

/** `AP_DOMAIN.TYPE` của phân hệ menu — theo quy ước TYPE = TÊN CỘT (`MENU_ITEM.MODULE_CODE`), chốt 22/09. */
export const MENU_MODULE_DOMAIN_TYPE = 'MODULE_CODE';

export interface MenuModuleOption {
  value: string;
  label: string;
}

/**
 * Danh sách phân hệ của `MENU_ITEM.MODULE_CODE`, lấy từ AP_DOMAIN (hanx chốt 26/10 — trước là hằng 3 mã
 * NHAP_HANG/XUAT_HANG/CHAT_LUONG ở `menu-item.const.ts`). Thêm phân hệ = thêm dòng AP_DOMAIN, không sửa code.
 *
 * Nạp một lần cho cả màn danh sách lẫn dialog; gọi hỏng thì lần `load()` sau thử lại.
 */
@Injectable({ providedIn: 'root' })
export class MenuModuleOptionService {
  private readonly apDomainService = inject(ApDomainService);

  private readonly options = signal<MenuModuleOption[]>([]);
  private requested = false;

  readonly moduleOptions = this.options.asReadonly();

  load(): void {
    if (this.requested) {
      return;
    }
    this.requested = true;
    this.apDomainService.getByTypeActive(MENU_MODULE_DOMAIN_TYPE).subscribe({
      next: (rows) => this.options.set((rows ?? []).map((row) => ({ value: row.code, label: row.name }))),
      error: () => {
        this.requested = false;
      },
    });
  }

  /** Tên phân hệ theo mã; chưa nạp xong / mã lạ thì trả nguyên mã. */
  labelOf(code: string): string {
    return this.options().find((opt) => opt.value === code)?.label ?? code;
  }
}
