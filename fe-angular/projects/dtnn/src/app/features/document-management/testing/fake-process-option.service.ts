import { type ProcessGroupOption, type ProcessOption, ProcessOptionService } from '@core/services/process-option.service';
import { type Observable, of } from 'rxjs';

const opt = (value: string, label: string): ProcessOption => ({ value, label });

const CATEGORIES = [opt('LT', 'Lương thực'), opt('MUOI', 'Muối'), opt('VT-CHCN', 'Vật tư, thiết bị cứu hộ, cứu nạn')];

/** Nhóm hàng của menu (`{MENU}_CATEGORY_CODE`): vật tư gom `VT-CHCN` dưới mã nhóm `VT`. */
const GROUPS: ProcessGroupOption[] = [
  { ...opt('LT', 'Lương thực'), categoryCodes: ['LT'] },
  { ...opt('MUOI', 'Muối'), categoryCodes: ['MUOI'] },
  { ...opt('VT', 'Vật tư, thiết bị cứu hộ, cứu nạn'), categoryCodes: ['VT-CHCN'] },
];

const IMPORT_FULL = [
  opt('NHAP_DTHAU', 'Nhập theo kế hoạch'),
  opt('NHAP_TTIEP', 'Mua trực tiếp rộng rãi cho mọi đối tượng'),
  opt('NHAP_DCNB', 'Điều chuyển nội bộ'),
  opt('NHAP_CLKK_DK', 'Nhập chênh lệch kiểm kê'),
  opt('NHAP_KHAC', 'Nhập khác'),
];
/** Vật tư chỉ có 2 hình thức nhập (md `0-thiet-ke-tong-quan.md` 2.2). */
const IMPORT_VT = [opt('NHAP_DTHAU', 'Nhập theo kế hoạch'), opt('NHAP_KHAC', 'Nhập khác')];
const EXPORT_ALL = [
  opt('XUAT_XBAN', 'Xuất theo kế hoạch'),
  opt('XUAT_CTRO', 'Xuất cấp, đột xuất cấp bách'),
  opt('XUAT_THUY', 'Xuất tiêu hủy'),
  opt('XUAT_XKHAC', 'Xuất khác'),
];

/** Bản giả của `ProcessOptionService` (GOODS_CATEGORY + AP_DOMAIN theo mã menu) cho test — không gọi HTTP. */
export class FakeProcessOptionService
  implements Pick<ProcessOptionService, 'goodsCategories' | 'goodsGroups' | 'methodOptions'>
{
  goodsCategories(): Observable<ProcessOption[]> {
    return of(CATEGORIES);
  }

  goodsGroups(menuCode?: string | null): Observable<ProcessGroupOption[]> {
    return of(menuCode ? GROUPS : []);
  }

  methodOptions(menuCode?: string | null, groupCode?: string | null): Observable<ProcessOption[]> {
    if (!(menuCode && groupCode)) {
      return of([]);
    }
    if (menuCode.startsWith('XUAT')) {
      return of(EXPORT_ALL);
    }
    return of(groupCode === 'VT' ? IMPORT_VT : IMPORT_FULL);
  }
}

export const fakeProcessOptionProvider = { provide: ProcessOptionService, useClass: FakeProcessOptionService };
