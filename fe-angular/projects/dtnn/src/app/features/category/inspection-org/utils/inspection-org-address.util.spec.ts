import { ApDomain } from '../../ap-domain/dto/ap-domain.dto';
import { ProvinceOption, WardOption } from '../dto/inspection-org.dto';
import { toCodeOptions, toProvinceOptions, toWardOptions, wardsOfProvince } from './inspection-org-address.util';

const row = (over: Partial<ApDomain>): ApDomain => ({ id: 1, type: 'T', code: 'C', name: 'Tên', status: 1, ...over });

describe('inspection-org-address.util', () => {
  describe('toCodeOptions()', () => {
    it('lưu mã, hiển thị tên; bỏ dòng thiếu mã; null/undefined thì rỗng', () => {
      expect(toCodeOptions([row({ code: 'GiamDinh', name: 'Giám định' }), row({ code: '' })])).toEqual([
        { value: 'GiamDinh', label: 'Giám định' },
      ]);
      expect(toCodeOptions(null)).toEqual([]);
      expect(toCodeOptions(undefined)).toEqual([]);
    });
  });

  describe('toProvinceOptions()', () => {
    it('lưu TÊN (VALUE) như WAREHOUSE.PROVINCE, giữ mã để lọc phường/xã', () => {
      expect(toProvinceOptions([row({ code: 'HO_CHI_MINH', name: 'TP. Hồ Chí Minh', value: 'TP. Hồ Chí Minh' })])).toEqual([
        { value: 'TP. Hồ Chí Minh', label: 'TP. Hồ Chí Minh', code: 'HO_CHI_MINH' },
      ]);
    });

    it('thiếu VALUE thì dùng NAME, rồi tới CODE', () => {
      expect(toProvinceOptions([row({ code: 'HA_NOI', name: 'Hà Nội', value: undefined })])[0].value).toBe('Hà Nội');
      expect(toProvinceOptions([row({ code: 'X', name: '', value: undefined })])[0].value).toBe('X');
    });
  });

  describe('toWardOptions()', () => {
    it('DESCRIPTION là mã tỉnh cha; khoảng trắng thì coi như không có', () => {
      const [a, b] = toWardOptions([
        row({ code: 'HA_NOI__BA_DINH', name: 'Phường Ba Đình', value: 'Phường Ba Đình', description: ' HA_NOI ' }),
        row({ code: 'MO_COI', name: 'Phường Mồ Côi', description: '   ' }),
      ]);
      expect(a).toEqual({ value: 'Phường Ba Đình', label: 'Phường Ba Đình', provinceCode: 'HA_NOI' });
      expect(b.provinceCode).toBeUndefined();
    });
  });

  describe('wardsOfProvince()', () => {
    const provinces: ProvinceOption[] = [
      { value: 'Hà Nội', label: 'Hà Nội', code: 'HA_NOI' },
      { value: 'Hải Phòng', label: 'Hải Phòng', code: 'HAI_PHONG' },
    ];
    const wards: WardOption[] = [
      { value: 'Phường Ba Đình', label: 'Phường Ba Đình', provinceCode: 'HA_NOI' },
      { value: 'Phường Ngô Quyền', label: 'Phường Ngô Quyền', provinceCode: 'HAI_PHONG' },
      { value: 'Phường Mồ Côi', label: 'Phường Mồ Côi' },
    ];

    it('chỉ trả phường/xã thuộc tỉnh đã chọn', () => {
      expect(wardsOfProvince('Hà Nội', provinces, wards).map((w) => w.value)).toEqual(['Phường Ba Đình']);
    });

    it('chưa chọn tỉnh: form Thêm/Sửa không có phường/xã nào; ô lọc thì liệt kê tất cả', () => {
      expect(wardsOfProvince(null, provinces, wards)).toEqual([]);
      expect(wardsOfProvince(null, provinces, wards, true)).toEqual(wards);
    });

    it('tỉnh không tra được mã thì rỗng (không đoán)', () => {
      expect(wardsOfProvince('Tỉnh Lạ', provinces, wards)).toEqual([]);
    });
  });
});
