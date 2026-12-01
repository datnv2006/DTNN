import { ApDomain } from '../../ap-domain/dto/ap-domain.dto';
import { InspectionOrgOption, ProvinceOption, WardOption } from '../dto/inspection-org.dto';

/** `AP_DOMAIN` → option combobox; hiển thị `NAME`, lưu `CODE`. Dòng thiếu CODE bị bỏ. */
export function toCodeOptions(rows: ApDomain[] | null | undefined): InspectionOrgOption[] {
  return (rows ?? []).filter((r) => r.code).map((r) => ({ value: r.code, label: r.name || r.value || r.code }));
}

/** Tỉnh/TP: lưu và hiển thị TÊN (như `WAREHOUSE.PROVINCE`), giữ thêm `code` để lọc Phường/Xã. */
export function toProvinceOptions(rows: ApDomain[] | null | undefined): ProvinceOption[] {
  return (rows ?? [])
    .filter((r) => r.code)
    .map((r) => {
      const name = r.value || r.name || r.code;
      return { value: name, label: r.name || name, code: r.code };
    });
}

/** Phường/Xã: lưu và hiển thị TÊN; `DESCRIPTION` của dòng là mã tỉnh cha. */
export function toWardOptions(rows: ApDomain[] | null | undefined): WardOption[] {
  return (rows ?? [])
    .filter((r) => r.code)
    .map((r) => {
      const name = r.value || r.name || r.code;
      return { value: name, label: r.name || name, provinceCode: r.description?.trim() || undefined };
    });
}

/**
 * Phường/Xã của một tỉnh. Chưa chọn tỉnh hoặc không tra được mã tỉnh ⇒ trả danh sách rỗng
 * (form Thêm/Sửa) — dùng `allWhenNoProvince` cho ô LỌC, nơi chưa chọn tỉnh vẫn phải thấy mọi phường/xã.
 */
export function wardsOfProvince(
  provinceName: string | null | undefined,
  provinces: ProvinceOption[],
  wards: WardOption[],
  allWhenNoProvince = false,
): WardOption[] {
  if (!provinceName) {
    return allWhenNoProvince ? wards : [];
  }
  const code = provinces.find((p) => p.value === provinceName)?.code;
  return code ? wards.filter((w) => w.provinceCode === code) : [];
}
