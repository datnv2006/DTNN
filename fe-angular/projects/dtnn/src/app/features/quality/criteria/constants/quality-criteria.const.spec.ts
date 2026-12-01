import type { QualityOption } from '../../shared/dto/quality-common.dto';
import {
  CRITERIA_GOODS_SCOPE,
  CRITERIA_WAREHOUSE_SCOPE,
  QUALITY_CRITERIA_GOODS_EXPORT_FILE,
  QUALITY_CRITERIA_WAREHOUSE_EXPORT_FILE,
  QUALITY_DOMAIN_TYPE,
  QUALITY_ITEM_SECTION_OPTIONS,
  QUALITY_PRESERVATION_METHOD_OPTIONS,
  QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS,
  criteriaDisplayCode,
  formatPreservationMethodsCell,
  getPreservationMethodLabel,
  indicatorTypeLabelOf,
  isExpiryBeforeEffective,
  joinPreservationMethods,
  resolveIndicatorTypeCode,
  sectionTypeOf,
  withIndicatorTypeOption,
} from './quality-criteria.const';

const CATALOG: QualityOption<string>[] = [
  { value: 'CAM_QUAN', label: 'Cảm quan' },
  { value: 'HOA_LY', label: 'Hóa lý' },
  { value: 'KY_THUAT', label: 'Kỹ thuật' },
];

describe('quality-criteria.const', () => {
  describe('Hình thức bảo quản (md Yêu cầu về nhà kho 12/10)', () => {
    it('form chọn đúng 7 giá trị cố định của md, đúng thứ tự', () => {
      expect(QUALITY_PRESERVATION_METHOD_OPTIONS.map((o) => o.label)).toEqual([
        'Bảo quản kín, nạp khí N₂',
        'Bảo quản trong điều kiện áp suất thấp',
        'Bảo quản thông gió tự nhiên',
        'Bảo quản hút ẩm cơ học',
        'Bảo quản lạnh',
        'Kho khô thoáng, kê cách ẩm',
        'Đóng bao/thùng, phủ chống gỉ',
      ]);
      // Mã khớp backend (`QualityCriteriaExcelHelper`), mã lệch là lưu được nhưng bị API từ chối.
      expect(QUALITY_PRESERVATION_METHOD_OPTIONS.map((o) => o.value)).toEqual([
        'KinNapN2',
        'ApSuatThap',
        'ThongGioTuNhien',
        'HutAmCoHoc',
        'BaoQuanLanh',
        'KhoKhoThoang',
        'BaoThungChongGi',
      ]);
    });

    it('mã cũ của bộ đã lưu vẫn hiện nhãn tiếng Việt, mã lạ hiện nguyên mã, rỗng hiện rỗng', () => {
      expect(getPreservationMethodLabel('DoRoi')).toBe('Đổ rời');
      expect(getPreservationMethodLabel('LanhKho')).toBe('Lạnh khô');
      expect(getPreservationMethodLabel('BaoQuanLanh')).toBe('Bảo quản lạnh');
      expect(getPreservationMethodLabel('x?')).toBe('x?');
      expect(getPreservationMethodLabel(null)).toBe('');
    });

    it('ô danh sách hiện tối đa 2 giá trị rồi "; ...", trang xem hiện đủ', () => {
      const three = ['BaoQuanLanh', 'DoRoi', 'KhoKhoThoang'];
      expect(formatPreservationMethodsCell(three)).toBe('Bảo quản lạnh; Đổ rời; ...');
      expect(joinPreservationMethods(three)).toBe('Bảo quản lạnh; Đổ rời; Kho khô thoáng, kê cách ẩm');
    });
  });

  describe('cấu hình theo màn', () => {
    it('CẢ HAI màn có cây Loại hàng → Tên hàng và mặc định 6 dòng/trang (md 12/10 màn kho, md 21/10 màn chất lượng hàng)', () => {
      expect(CRITERIA_WAREHOUSE_SCOPE.goodsTree).toBeTrue();
      expect(CRITERIA_WAREHOUSE_SCOPE.defaultPageSize).toBe(6);
      expect(CRITERIA_GOODS_SCOPE.goodsTree).toBeTrue();
      expect(CRITERIA_GOODS_SCOPE.defaultPageSize).toBe(6);
    });

    it('hai màn vẫn tách nhau bằng nhóm và cờ kho: HANG không có Hình thức bảo quản', () => {
      expect(CRITERIA_GOODS_SCOPE.fixedGroup).toBe('HANG');
      expect(CRITERIA_GOODS_SCOPE.warehouseScope).toBeFalse();
      expect(CRITERIA_WAREHOUSE_SCOPE.fixedGroup).toBe('KHO');
      expect(CRITERIA_WAREHOUSE_SCOPE.warehouseScope).toBeTrue();
    });

    it('tên file xuất theo md: tiếng Việt không dấu nối bằng dấu "-"', () => {
      expect(QUALITY_CRITERIA_WAREHOUSE_EXPORT_FILE).toBe('Quan-ly-yeu-cau-ve-nha-kho.xlsx');
      expect(QUALITY_CRITERIA_GOODS_EXPORT_FILE).toBe('Quan-ly-yeu-cau-ve-chat-luong-hang.xlsx');
    });
  });

  describe('criteriaDisplayCode', () => {
    it('hiện Mã hàng DTQG ở cả hai màn (md 12/10 và 21/10); bộ cũ chưa gắn hàng rơi về mã nội bộ', () => {
      expect(criteriaDisplayCode({ criteriaCode: 'CTK-0001', goodsCode: '0101' })).toBe('0101');
      expect(criteriaDisplayCode({ criteriaCode: 'CTH-0001', goodsCode: '0101' })).toBe('0101');
      expect(criteriaDisplayCode({ criteriaCode: 'CTK-0001', goodsCode: null })).toBe('CTK-0001');
      expect(criteriaDisplayCode({ criteriaCode: 'CL-01', goodsCode: '' })).toBe('CL-01');
      expect(criteriaDisplayCode({})).toBe('');
    });
  });

  describe('isExpiryBeforeEffective (Ngày hết hiệu lực phải ≥ Ngày hiệu lực)', () => {
    const day = (y: number, m: number, d: number, hour = 0) => new Date(y, m - 1, d, hour, 30);

    it('true khi nhỏ hơn Ngày hiệu lực; false khi bằng hoặc lớn hơn (so theo NGÀY, bỏ giờ)', () => {
      expect(isExpiryBeforeEffective(day(2026, 10, 22), day(2026, 10, 21))).toBeTrue();
      expect(isExpiryBeforeEffective(day(2026, 10, 22, 23), day(2026, 10, 22, 1))).toBeFalse();
      expect(isExpiryBeforeEffective(day(2026, 10, 22), day(2026, 10, 23))).toBeFalse();
    });

    it('Ngày hết hiệu lực để trống (không bắt buộc) hoặc chưa có Ngày hiệu lực thì không kiểm', () => {
      expect(isExpiryBeforeEffective(day(2026, 10, 22), null)).toBeFalse();
      expect(isExpiryBeforeEffective(null, day(2026, 10, 1))).toBeFalse();
      expect(isExpiryBeforeEffective(undefined, undefined)).toBeFalse();
    });
  });

  describe('QUALITY_DOMAIN_TYPE', () => {
    it('khai AP_DOMAIN.TYPE của Loại chỉ tiêu dùng chung là INDICATOR_TYPE', () => {
      expect(QUALITY_DOMAIN_TYPE.INDICATOR_TYPE).toBe('INDICATOR_TYPE');
    });

    it('Đơn vị của chỉ tiêu con lấy từ danh mục dùng chung UNIT (md 21/10)', () => {
      expect(QUALITY_DOMAIN_TYPE.UNIT).toBe('UNIT');
    });
  });

  describe('QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS (fallback khi danh mục lỗi/rỗng)', () => {
    it('có đúng 2 dòng, value là MÃ danh mục', () => {
      expect(QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS).toEqual([
        { value: 'CAM_QUAN', label: 'Cảm quan' },
        { value: 'KY_THUAT', label: 'Kỹ thuật' },
      ]);
    });
  });

  describe('QUALITY_ITEM_SECTION_OPTIONS (fallback Chỉ tiêu chất lượng)', () => {
    it('6 loại theo md 21/10 (thêm Độ kín), value là MÃ danh mục INDICATOR_TYPE — không còn lưu nhãn "Chỉ tiêu …"', () => {
      expect(QUALITY_ITEM_SECTION_OPTIONS.map((o) => o.value)).toEqual([
        'CAM_QUAN',
        'KY_THUAT',
        'HOA_LY',
        'VI_SINH',
        'AN_TOAN',
        'DO_KIN',
      ]);
    });

    it('không còn danh mục LOAI_CHI_TIEU (không tồn tại trên server)', () => {
      expect((QUALITY_DOMAIN_TYPE as Record<string, string>)['ITEM_SECTION']).toBeUndefined();
    });
  });

  describe('sectionTypeOf', () => {
    it('"vi sinh" → VI_SINH, "an toàn" → AN_TOAN (dòng cũ của Chỉ tiêu chất lượng)', () => {
      expect(sectionTypeOf('Chỉ tiêu vi sinh')).toBe('VI_SINH');
      expect(sectionTypeOf('Chỉ tiêu an toàn')).toBe('AN_TOAN');
      expect(sectionTypeOf('Chỉ tiêu độ kín')).toBe('DO_KIN');
    });

    it('"cảm quan" → CAM_QUAN (không phân biệt hoa thường, nhận cả "Chỉ tiêu cảm quan")', () => {
      expect(sectionTypeOf('Cảm quan')).toBe('CAM_QUAN');
      expect(sectionTypeOf('Chỉ tiêu cảm quan')).toBe('CAM_QUAN');
    });

    it('"kỹ thuật" → KY_THUAT', () => {
      expect(sectionTypeOf('Kỹ thuật')).toBe('KY_THUAT');
      expect(sectionTypeOf('Chỉ tiêu kỹ thuật')).toBe('KY_THUAT');
    });

    it('"hóa lý" → HOA_LY', () => {
      expect(sectionTypeOf('Hóa lý')).toBe('HOA_LY');
      expect(sectionTypeOf('Chỉ tiêu hóa lý')).toBe('HOA_LY');
    });

    it('không còn trả mã cũ SENSORY/TECHNICAL', () => {
      expect(sectionTypeOf('Cảm quan')).not.toBe('SENSORY');
      expect(sectionTypeOf('Kỹ thuật')).not.toBe('TECHNICAL');
    });

    it('loại khác, rỗng hoặc null → null', () => {
      expect(sectionTypeOf('Chỉ tiêu chất lượng')).toBeNull();
      expect(sectionTypeOf('')).toBeNull();
      expect(sectionTypeOf(null)).toBeNull();
      expect(sectionTypeOf(undefined)).toBeNull();
    });
  });

  describe('resolveIndicatorTypeCode', () => {
    it('có sectionType thì dùng đúng sectionType, bỏ qua sectionTitle', () => {
      expect(resolveIndicatorTypeCode(CATALOG, 'HOA_LY', 'Cảm quan')).toBe('HOA_LY');
    });

    it('sectionType có khoảng trắng thừa thì cắt đi', () => {
      expect(resolveIndicatorTypeCode(CATALOG, ' KY_THUAT ', null)).toBe('KY_THUAT');
    });

    it('không có sectionType thì suy từ sectionTitle (dòng cũ của Chỉ tiêu kho)', () => {
      expect(resolveIndicatorTypeCode(CATALOG, null, 'Cảm quan')).toBe('CAM_QUAN');
      expect(resolveIndicatorTypeCode(CATALOG, '', 'Kỹ thuật')).toBe('KY_THUAT');
    });

    it('sectionTitle không suy được mã nhưng khớp nhãn danh mục thì lấy mã của nhãn đó', () => {
      const catalog = [...CATALOG, { value: 'VI_SINH', label: 'Vi sinh' }];
      expect(resolveIndicatorTypeCode(catalog, null, ' vi sinh ')).toBe('VI_SINH');
    });

    it('không suy được gì → null', () => {
      expect(resolveIndicatorTypeCode(CATALOG, null, 'Chỉ tiêu chất lượng')).toBeNull();
      expect(resolveIndicatorTypeCode(CATALOG, undefined, undefined)).toBeNull();
    });
  });

  describe('withIndicatorTypeOption', () => {
    it('mã đã có trong danh mục thì giữ nguyên danh sách', () => {
      expect(withIndicatorTypeOption(CATALOG, 'CAM_QUAN', 'Cảm quan')).toEqual(CATALOG);
    });

    it('mã cũ không có trong danh mục thì nối thêm option, nhãn lấy theo fallbackLabel', () => {
      const result = withIndicatorTypeOption(CATALOG, 'SENSORY', 'Cảm quan (cũ)');
      expect(result).toHaveSize(4);
      expect(result[3]).toEqual({ value: 'SENSORY', label: 'Cảm quan (cũ)' });
    });

    it('không có fallbackLabel thì dùng chính mã làm nhãn', () => {
      expect(withIndicatorTypeOption(CATALOG, 'SENSORY', null)[3]).toEqual({ value: 'SENSORY', label: 'SENSORY' });
    });

    it('code rỗng/null thì không nối gì', () => {
      expect(withIndicatorTypeOption(CATALOG, null, 'x')).toEqual(CATALOG);
      expect(withIndicatorTypeOption(CATALOG, '', 'x')).toEqual(CATALOG);
    });

    it('không sửa mảng đầu vào', () => {
      const input = [...CATALOG];
      withIndicatorTypeOption(input, 'SENSORY', 'x');
      expect(input).toEqual(CATALOG);
    });
  });

  describe('indicatorTypeLabelOf', () => {
    it('trả nhãn của mã đã chọn', () => {
      expect(indicatorTypeLabelOf(CATALOG, 'HOA_LY')).toBe('Hóa lý');
    });

    it('mã không có trong danh mục hoặc rỗng → null', () => {
      expect(indicatorTypeLabelOf(CATALOG, 'XXX')).toBeNull();
      expect(indicatorTypeLabelOf(CATALOG, null)).toBeNull();
    });
  });
});
