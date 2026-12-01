/** Danh mục Loại kiểm tra chuẩn hóa (mã số AP_DOMAIN INSPECTION_KIND_LT / _VT, nhãn tiếng Việt và thứ tự). */
export interface InspectionKindDefinition {
  code: string;
  label: string;
  order: number;
}

export const PRESERVATION_INSPECTION_KIND_DEFS: readonly InspectionKindDefinition[] = [
  { code: '0', label: 'Trước khi nhập kho', order: 1 },
  { code: '6', label: 'Sau khi nhập tạm', order: 2 },
  { code: '1', label: 'Sau khi nhập kho', order: 3 },
  { code: '7', label: 'Trước khi hết hạn lưu kho', order: 4 },
  { code: '2', label: 'Định kỳ', order: 5 },
  { code: '3', label: 'Đột xuất', order: 6 },
  { code: '4', label: 'Trước khi xuất kho', order: 7 },
  { code: '5', label: 'Sau khi xuất kho', order: 8 },
];

/** 7-8 giá trị chuẩn của Loại kiểm tra (hợp của 2 bộ lương thực và vật tư). */
export const PRESERVATION_INSPECTION_KINDS: readonly string[] = PRESERVATION_INSPECTION_KIND_DEFS.map((k) => k.label);

/** Thứ tự ưu tiên nhóm Loại kiểm tra trên bảng lịch sử biên bản/phiếu (hỗ trợ cả mã code lẫn nhãn tiếng Việt). */
export const INSPECTION_KIND_ORDER: Record<string, number> = {
  // Nhãn tiếng Việt
  'Trước khi nhập kho': 1,
  'Sau khi nhập tạm': 2,
  'Sau khi nhập kho': 3,
  'Trước khi hết hạn lưu kho': 4,
  'Định kỳ': 5,
  'Đột xuất': 6,
  'Trước khi xuất kho': 7,
  'Sau khi xuất kho': 8,
  // Mã số AP_DOMAIN (INSPECTION_KIND_LT / INSPECTION_KIND_VT)
  '0': 1,
  '6': 2,
  '1': 3,
  '7': 4,
  '2': 5,
  '3': 6,
  '4': 7,
  '5': 8,
};

/** Chuyển đổi Loại kiểm tra sang tên hiển thị (nhận diện cả mã code '0'..'7' và nhãn tiếng Việt). */
export function getInspectionKindLabel(codeOrName?: string | null): string {
  if (!codeOrName) {
    return '';
  }
  const trimmed = codeOrName.trim();
  const codeMap: Record<string, string> = {
    '0': 'Trước khi nhập kho',
    '1': 'Sau khi nhập kho',
    '2': 'Định kỳ',
    '3': 'Đột xuất',
    '4': 'Trước khi xuất kho',
    '5': 'Sau khi xuất kho',
    '6': 'Sau khi nhập tạm',
    '7': 'Trước khi hết hạn lưu kho',
  };
  return codeMap[trimmed] || trimmed;
}

export interface DocTypeDefinition {
  ten: string;
  ma: string;
  nhom: 'luong-thuc-muoi' | 'vat-tu' | 'chung';
  manHinh: string;
  mauSo?: string;
  chanKy: string[];
}

/**
 * 17 loại biên bản / phiếu trong phạm vi Quản lý chất lượng (đặc tả tra-cuu-nhat-ky-bao-quan.md:21-27).
 * KHÔNG bao gồm Sổ theo dõi bảo quản trong combobox loại biên bản/phiếu (sổ xem ở popup riêng).
 */
export const PRESERVATION_DOC_TYPES: readonly DocTypeDefinition[] = [
  // Lương thực, muối (8 loại)
  {
    ten: 'Biên bản bàn giao hồ sơ',
    ma: 'BBBGHS',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['P.KTBQ', 'ĐẠI DIỆN LÃNH ĐẠO CHI CỤC', 'ĐẠI DIỆN BÊN CUNG CẤP HÀNG', 'PHÒNG QUẢN LÝ HÀNG'],
  },
  {
    ten: 'Phiếu kiểm tra chất lượng',
    ma: 'PKTCL',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI GIAO HÀNG', 'KỸ THUẬT VIÊN BẢO QUẢN TC', 'THỦ KHO', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Phiếu kiểm nghiệm chất lượng',
    ma: 'PKNCL',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI KIỂM NGHIỆM', 'TRƯỞNG PHÒNG KTKBQ', 'CHI CỤC TRƯỞNG'],
  },
  {
    ten: 'Biên bản lấy mẫu',
    ma: 'BBLM',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẤY MẪU', 'ĐẠI DIỆN CƠ SỞ', 'TRƯỞNG ĐOÀN KIỂM TRA'],
  },
  {
    ten: 'Biên bản bàn giao mẫu',
    ma: 'BBBGM',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI GIAO MẪU', 'CƠ QUAN THỬ NGHIỆM MẪU'],
  },
  {
    ten: 'Biên bản thành lập đoàn kiểm tra',
    ma: 'BBTLDKT',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẬP', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Biên bản nhập đầy kho',
    ma: 'BBNDK',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    mauSo: 'M06-HD',
    chanKy: ['THỦ KHO', 'KTV BẢO QUẢN', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Biên bản kết thúc nhập kho',
    ma: 'BBKTNK',
    nhom: 'luong-thuc-muoi',
    manHinh: 'Kiểm tra chất lượng',
    mauSo: 'M06-KT',
    chanKy: ['THỦ KHO', 'KTV BẢO QUẢN', 'TRƯỞNG ĐIỂM KHO'],
  },

  // Vật tư, thiết bị (9 loại)
  {
    ten: 'Biên bản kiểm tra kỹ thuật',
    ma: 'BBKTKT',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẬP', 'TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN'],
  },
  {
    ten: 'Biên bản kiểm tra ngoại quan',
    ma: 'BBKTNQ',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẬP', 'TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN'],
  },
  {
    ten: 'Biên bản lắp dựng, vận hành',
    ma: 'BBLDVH',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['ĐẠI DIỆN ĐƠN VỊ CUNG CẤP HÀNG', 'ĐẠI DIỆN CỤC DTNN KHU VỰC'],
  },
  {
    ten: 'Biên bản lấy mẫu vật tư thiết bị',
    ma: 'BBLM',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẤY MẪU', 'ĐẠI DIỆN CƠ SỞ', 'TRƯỞNG ĐOÀN KIỂM TRA'],
  },
  {
    ten: 'Biên bản bàn giao mẫu vật tư - thiết bị',
    ma: 'BBBGM',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI GIAO MẪU', 'CƠ QUAN THỬ NGHIỆM MẪU'],
  },
  {
    ten: 'Biên bản tạm giao - nhận',
    ma: 'BBTGN',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['THỦ KHO', 'KTV BẢO QUẢN', 'KẾ TOÁN VIÊN', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Biên bản đối chiếu các chỉ tiêu chất lượng',
    ma: 'BBCT',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI LẬP', 'TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN'],
  },
  {
    ten: 'Phiếu kiểm tra chất lượng',
    ma: 'PKTCL',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI GIAO HÀNG', 'KỸ THUẬT VIÊN BẢO QUẢN TC', 'THỦ KHO', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Phiếu kiểm nghiệm chất lượng',
    ma: 'PKNCL',
    nhom: 'vat-tu',
    manHinh: 'Kiểm tra chất lượng',
    chanKy: ['NGƯỜI KIỂM NGHIỆM', 'TRƯỞNG PHÒNG KTKBQ', 'CHI CỤC TRƯỞNG'],
  },

  // Quy trình kiểm tra kho (2 loại áp dụng mọi loại hàng)
  {
    ten: 'Biên bản nghiệm thu bảo quản',
    ma: 'BBNTBQ',
    nhom: 'chung',
    manHinh: 'Quy trình kiểm tra kho',
    chanKy: ['THỦ KHO', 'KTV BẢO QUẢN', 'TRƯỞNG ĐIỂM KHO'],
  },
  {
    ten: 'Biên bản bàn giao kho',
    ma: 'BBBGK',
    nhom: 'chung',
    manHinh: 'Quy trình kiểm tra kho',
    chanKy: ['THỦ KHO', 'KTV BẢO QUẢN', 'TRƯỞNG ĐIỂM KHO'],
  },
];

/** Tên riêng của Sổ theo dõi bảo quản (không nằm trong combobox loại biên bản/phiếu). */
export const TEN_SO_THEO_DOI_BAO_QUAN = 'Sổ theo dõi bảo quản';

/** Khung thông tin mẫu cho popup xem trước. */
export function getDocSignRoles(docType: string): string[] {
  const match = PRESERVATION_DOC_TYPES.find((d) => d.ma === docType || d.ten === docType);
  return match?.chanKy ?? ['NGƯỜI LẬP', 'TRƯỞNG ĐIỂM KHO'];
}

export function getDocFormCode(docType: string): string {
  const match = PRESERVATION_DOC_TYPES.find((d) => d.ma === docType || d.ten === docType);
  return match?.mauSo ?? '';
}

/**
 * Lấy tên hiển thị của loại biên bản/phiếu theo thiết kế database-design:
 * - Nếu lấy được tên bên bảng DOC_TYPE (docTypeName khác rỗng và khác docTypeCode) thì hiển thị tên đó.
 * - Nếu không lấy được tên bên bảng DOC_TYPE (chưa khai báo trong danh mục) thì giữ nguyên mã code (docTypeCode).
 */
export function getPreservationDocTypeName(docTypeCode?: string | null, docTypeName?: string | null): string {
  const code = docTypeCode?.trim() || '';
  const name = docTypeName?.trim() || '';
  //Nếu lấy được doc_name từ bảng DOC_TYPE thì dùng tên, ngược lại giữ nguyên mã code
  if (name && name !== code) {
    return name;
  }
  return code || '—';
}
