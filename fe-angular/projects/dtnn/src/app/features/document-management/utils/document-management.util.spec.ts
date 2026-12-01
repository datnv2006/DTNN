import type { DocumentManagement } from '../dto/document-management.dto';
import {
  canEditDocumentManagement,
  directionOfNhapXuat,
  documentNoOf,
  hinhThucOptionsOf,
  isoToDmy,
  labelOfOption,
  lyDoOf,
  methodKey,
  withCurrentOption,
} from './document-management.util';

const row = (over: Partial<DocumentManagement> = {}): DocumentManagement => ({
  id: 1,
  docTypeCode: 'QDNH',
  nhapXuat: 'nhap',
  documentNo: '09/QĐ-DTNN',
  trangThai: 'DuThao',
  trangThaiThucHien: 'ChuaThucHien',
  source: 'soan-thao',
  ...over,
});

describe('document-management.util', () => {
  describe('hiển thị dòng', () => {
    it('Số văn bản lấy nguyên giá trị BE trả, trống thì rỗng', () => {
      expect(documentNoOf(row())).toBe('09/QĐ-DTNN');
      expect(documentNoOf(row({ documentNo: null }))).toBe('');
    });

    it('lý do chỉ hiện với Từ chối / Hủy', () => {
      expect(lyDoOf(row({ trangThai: 'TuChoi', lyDo: 'Thiếu căn cứ' }))).toBe('Thiếu căn cứ');
      expect(lyDoOf(row({ trangThai: 'DaHuy', lyDo: 'Đổi nhu cầu' }))).toBe('Đổi nhu cầu');
      expect(lyDoOf(row({ trangThai: 'DuThao', lyDo: 'Không hiện' }))).toBe('');
      expect(lyDoOf(row({ trangThai: 'TuChoi', lyDo: null }))).toBe('');
    });

    it('chỉ Dự thảo lập tại hệ này và chưa thực hiện mới hiện Sửa / Xóa', () => {
      expect(canEditDocumentManagement(row())).toBeTrue();
      expect(canEditDocumentManagement(row({ trangThai: 'DaDuyet' }))).toBeFalse();
      expect(canEditDocumentManagement(row({ trangThaiThucHien: 'DangThucHien' }))).toBeFalse();
      expect(canEditDocumentManagement(row({ source: 'ke-hoach' }))).toBeFalse();
      expect(canEditDocumentManagement(null)).toBeFalse();
    });

    it('ngày ISO → dd/MM/yyyy, giá trị lạ trả nguyên', () => {
      expect(isoToDmy('2026-10-21')).toBe('21/10/2026');
      expect(isoToDmy('hôm qua')).toBe('hôm qua');
      expect(isoToDmy(null)).toBe('');
    });
  });

  describe('danh mục', () => {
    it('giữ giá trị cũ ngoài danh mục để không mất dữ liệu', () => {
      const opts = [{ label: 'A', value: 'A' }];
      expect(withCurrentOption(opts, 'A')).toBe(opts);
      expect(withCurrentOption(opts, 'Cũ').map((o) => o.value)).toEqual(['A', 'Cũ']);
      expect(withCurrentOption(opts, null)).toBe(opts);
    });

    it('nhãn từ mã; mã ngừng dùng hoặc chưa nạp thì hiện chính mã', () => {
      const list = [{ value: 'LT', label: 'Lương thực' }];
      expect(labelOfOption(list, 'LT')).toBe('Lương thực');
      expect(labelOfOption(list, 'CU')).toBe('CU');
      expect(labelOfOption(list, null)).toBe('');
    });

    it('Nhập/Xuất → chiều của AP_DOMAIN', () => {
      expect(directionOfNhapXuat('nhap')).toBe('IMPORT');
      expect(directionOfNhapXuat('xuat')).toBe('EXPORT');
    });

    describe('Hình thức theo Nhập/Xuất × Loại hàng', () => {
      const o = (value: string) => ({ value, label: value });
      const methods = {
        [methodKey('IMPORT', 'LT')]: [o('NHAP_DTHAU'), o('NHAP_TTIEP'), o('NHAP_KHAC')],
        [methodKey('IMPORT', 'VT-CHCN')]: [o('NHAP_DTHAU'), o('NHAP_KHAC')],
        [methodKey('EXPORT', 'LT')]: [o('XUAT_XBAN'), o('XUAT_XKHAC')],
        [methodKey('EXPORT', 'VT-CHCN')]: [o('XUAT_XBAN'), o('XUAT_BHANH'), o('XUAT_XKHAC')],
      };
      const codes = (nx: 'nhap' | 'xuat' | null, loaiHang?: string | null): string[] =>
        hinhThucOptionsOf(methods, nx, loaiHang).map((x) => x.value);

      it('chọn Loại hàng thì chỉ bộ của loại hàng đó (Vật tư ít hình thức nhập hơn Lương thực)', () => {
        expect(codes('nhap', 'LT')).toEqual(['NHAP_DTHAU', 'NHAP_TTIEP', 'NHAP_KHAC']);
        expect(codes('nhap', 'VT-CHCN')).toEqual(['NHAP_DTHAU', 'NHAP_KHAC']);
        expect(codes('xuat', 'VT-CHCN')).toEqual(['XUAT_XBAN', 'XUAT_BHANH', 'XUAT_XKHAC']);
      });

      it('chưa chọn Loại hàng thì gộp các bộ của chiều đó, khử trùng theo mã', () => {
        expect(codes('nhap')).toEqual(['NHAP_DTHAU', 'NHAP_TTIEP', 'NHAP_KHAC']);
        expect(codes('xuat')).toEqual(['XUAT_XBAN', 'XUAT_XKHAC', 'XUAT_BHANH']);
      });

      it('chưa chọn Nhập/Xuất thì gộp cả hai chiều; chưa nạp hoặc loại hàng lạ thì rỗng', () => {
        expect(codes(null)).toHaveSize(6);
        expect(codes('nhap', 'KHONG_CO')).toEqual([]);
        expect(hinhThucOptionsOf({}, 'nhap', 'LT')).toEqual([]);
      });
    });
  });
});
