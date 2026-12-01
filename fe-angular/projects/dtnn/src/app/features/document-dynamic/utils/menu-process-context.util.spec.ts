import type { ProcessGroupOption } from '@core/services/process-option.service';
import type { MenuItemProcess } from '@features/menu-item/dto/menu-item.dto';
import type { WfNode } from '../dto/document-dynamic.dto';
import {
  activeProcs,
  findProc,
  flattenStepDocs,
  matchGroupPreset,
  pickDefault,
  sortMethodsByProcs,
} from './menu-process-context.util';

/** `CATEGORY_CODE` = mã nhóm hàng của menu (AP_DOMAIN `{MENU}_CATEGORY_CODE`), METHOD = mã hình thức của nhóm đó. */
const proc = (categoryCode: string | null, method: string | null, sortOrder: number, status = 1): MenuItemProcess => ({
  menuCode: 'NHAP_HANG_QT',
  categoryCode: categoryCode ?? undefined,
  method: method ?? undefined,
  processKey: `NHAP_${categoryCode}_${method}`,
  sortOrder,
  status,
});

describe('menu-process-context.util', () => {
  const procs = [proc('LT', 'NHAP_DTHAU', 1), proc('LT', 'NHAP_TTIEP', 2), proc('VT-CHCN', 'NHAP_KHAC', 1)];

  describe('matchGroupPreset', () => {
    const groups: ProcessGroupOption[] = [
      { value: 'LT', label: 'Lương thực', categoryCodes: ['LT'] },
      { value: 'VT', label: 'Vật tư', categoryCodes: ['VT-CHCN', 'VT-DVCN'] },
    ];

    it('preset là mã nhóm thì giữ nguyên', () => {
      expect(matchGroupPreset(groups, 'VT')).toBe('VT');
      expect(matchGroupPreset(groups, 'LT')).toBe('LT');
    });

    it('preset là mã GOODS_CATEGORY nằm trong categoryCodes (link thông báo cũ) thì quy về mã nhóm', () => {
      expect(matchGroupPreset(groups, 'VT-CHCN')).toBe('VT');
      expect(matchGroupPreset(groups, 'VT-DVCN')).toBe('VT');
    });

    it('không khớp, rỗng, hoặc chưa có nhóm nào thì null (không suy theo tiền tố)', () => {
      expect(matchGroupPreset(groups, 'MUOI')).toBeNull();
      expect(matchGroupPreset(groups, 'VT-XYZ')).toBeNull();
      expect(matchGroupPreset(groups, null)).toBeNull();
      expect(matchGroupPreset(groups, '')).toBeNull();
      expect(matchGroupPreset([], 'LT')).toBeNull();
    });
  });

  it('bỏ tổ hợp ngừng dùng và xếp theo SORT_ORDER', () => {
    const result = activeProcs([proc('LT', 'B', 2), proc('LT', 'A', 1), proc('LT', 'X', 0, 0)]);
    expect(result.map((p) => p.method)).toEqual(['A', 'B']);
  });

  it('tìm đúng tổ hợp theo cặp, cặp chưa map trả null', () => {
    expect(findProc(procs, 'VT-CHCN', 'NHAP_KHAC')?.processKey).toBe('NHAP_VT-CHCN_NHAP_KHAC');
    expect(findProc(procs, 'VT-CHCN', 'NHAP_DTHAU')).toBeNull();
    expect(findProc(procs, null, null)).toBeNull();
  });

  it('thanh Hình thức xếp theo SORT_ORDER của tổ hợp (md §2.2), không theo AP_DOMAIN.ID; chưa map đứng sau', () => {
    // AP_DOMAIN NHAP_HANG_QT_METHOD_LT theo ID trên DEV: CLKK_DK · DCNB · DTHAU · KHAC · TTIEP (+ CLKK_CUC chưa map)
    const byId = ['NHAP_CLKK_CUC', 'NHAP_CLKK_DK', 'NHAP_DCNB', 'NHAP_DTHAU', 'NHAP_KHAC', 'NHAP_TTIEP'].map((value) => ({
      value,
      label: value,
    }));
    const lt = activeProcs([
      proc('LT', 'NHAP_KHAC', 7),
      proc('LT', 'NHAP_DTHAU', 1),
      proc('LT', 'NHAP_CLKK_DK', 5),
      proc('LT', 'NHAP_TTIEP', 2),
      proc('LT', 'NHAP_DCNB', 4),
      proc('VT', 'NHAP_KHAC', 0),
    ]);
    expect(sortMethodsByProcs(byId, lt, 'LT').map((m) => m.value)).toEqual([
      'NHAP_DTHAU',
      'NHAP_TTIEP',
      'NHAP_DCNB',
      'NHAP_CLKK_DK',
      'NHAP_KHAC',
      'NHAP_CLKK_CUC',
    ]);
    // tổ hợp của nhóm khác không ảnh hưởng; mảng gốc giữ nguyên
    expect(byId[0].value).toBe('NHAP_CLKK_CUC');
    expect(sortMethodsByProcs(byId, [], 'LT').map((m) => m.value)).toEqual(byId.map((m) => m.value));
  });

  it('mặc định chọn giá trị đầu tiên ĐÃ có quy trình, không có thì giá trị đầu, rỗng thì null', () => {
    const goods = [
      { value: 'M4', label: 'Muối' },
      { value: 'LT', label: 'Lương thực' },
    ];
    const hasProc = (code: string): boolean => procs.some((p) => p.categoryCode === code);
    expect(pickDefault(goods, hasProc)).toBe('LT');
    expect(pickDefault([{ value: 'M4', label: 'Muối' }], hasProc)).toBe('M4');
    expect(pickDefault([], hasProc)).toBeNull();
  });

  it('làm phẳng cây bước theo thứ tự luồng, bỏ node nhóm không khai docType, ưu tiên treeLabel', () => {
    const nodes: WfNode[] = [
      { wfStepId: 1, stepKey: 'qd', label: 'Quyết định nhập hàng', docType: 'QDNH' },
      {
        wfStepId: 2,
        stepKey: 'nhom',
        label: 'Quản lý nhập hàng',
        children: [
          { wfStepId: 3, stepKey: 'pnk', label: 'Phiếu nhập kho', treeLabel: 'PNK', docType: ' PNK ' },
          { wfStepId: 4, stepKey: 'trong', label: 'Bước chưa khai', docType: '' },
        ],
      },
    ];
    expect(flattenStepDocs(nodes)).toEqual([
      { stepKey: 'qd', label: 'Quyết định nhập hàng', docType: 'QDNH' },
      { stepKey: 'pnk', label: 'PNK', docType: 'PNK' },
    ]);
    expect(flattenStepDocs(null)).toEqual([]);
  });
});
