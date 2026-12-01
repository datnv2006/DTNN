import {
  PRESERVATION_BOOK_PERMISSION,
  PRESERVATION_BOOK_STATUS_OPTIONS,
  PRESERVATION_LOG_PERMISSION,
  clusterOfCategory,
  contractOptionKey,
  extractBrokenRatio,
  getCheckTypeLabel,
  getLogStatusLabel,
  matchContractLine,
  resolveContractGoodsId,
  sortCheckTypes,
  toContractOptions,
  toStatusOptions,
  withAdhocCheckType,
} from './preservation-book.const';

/**
 * Khoá lại bảng nút theo trạng thái của `So-bao-quan.md`.
 *
 * Viết test cho một object hằng nghe hơi thừa, nhưng đây là quy tắc NGHIỆP VỤ vừa bị BA đảo chiều
 * (16/09: "Từ chối KHÔNG cho sửa/xóa", trước đó tài liệu cho sửa). Không khoá lại thì lần sau đọc
 * bản đặc tả cũ là có người sửa ngược mà không ai thấy.
 */
describe('PRESERVATION_BOOK_PERMISSION', () => {
  const { canEdit, canSubmit, canApprove, canDelete } = PRESERVATION_BOOK_PERMISSION;

  it('Dự thảo: sửa · gửi duyệt · xóa đều được, KHÔNG phê duyệt (Nhân bản đã bỏ theo BA — tester 21/10)', () => {
    expect(canEdit('DuThao')).toBeTrue();
    expect(canSubmit('DuThao')).toBeTrue();
    expect(canDelete('DuThao')).toBeTrue();
    expect(canApprove('DuThao')).toBeFalse();
  });

  it('Từ chối: CHỈ được Xem — không sửa, không gửi lại, không xóa', () => {
    expect(canEdit('TuChoi')).toBeFalse();
    expect(canSubmit('TuChoi')).toBeFalse();
    expect(canDelete('TuChoi')).toBeFalse();
    expect(canApprove('TuChoi')).toBeFalse();
  });

  it('Chờ duyệt: chỉ phê duyệt/từ chối', () => {
    expect(canApprove('ChoDuyet')).toBeTrue();
    expect(canEdit('ChoDuyet')).toBeFalse();
    expect(canSubmit('ChoDuyet')).toBeFalse();
    expect(canDelete('ChoDuyet')).toBeFalse();
  });

  it('Đã duyệt: không sửa/gửi/xóa/phê duyệt', () => {
    expect(canEdit('DaDuyet')).toBeFalse();
    expect(canSubmit('DaDuyet')).toBeFalse();
    expect(canDelete('DaDuyet')).toBeFalse();
    expect(canApprove('DaDuyet')).toBeFalse();
  });

  it('canDecide: chỉ Chờ duyệt VÀ canSign = true mới hiện Phê duyệt/Từ chối', () => {
    const { canDecide } = PRESERVATION_BOOK_PERMISSION;
    expect(canDecide('ChoDuyet', true)).toBeTrue();
    expect(canDecide('ChoDuyet', false)).toBeFalse();
    expect(canDecide('ChoDuyet', null)).toBeFalse();
    expect(canDecide('ChoDuyet')).toBeFalse();
    expect(canDecide('DuThao', true)).toBeFalse();
    expect(canDecide('DaDuyet', true)).toBeFalse();
  });

  it('Bản ghi chưa có trạng thái (vừa dựng form) coi như Dự thảo', () => {
    expect(canEdit(null)).toBeTrue();
    expect(canSubmit(undefined)).toBeTrue();
    expect(canDelete(null)).toBeTrue();
  });

  it('Mã lạ từ luồng duyệt khác KHÔNG mở thêm quyền nào', () => {
    for (const fn of [canEdit, canSubmit, canApprove, canDelete]) {
      expect(fn('DaHuy')).toBeFalse();
      expect(fn('ChoKy')).toBeFalse();
    }
  });
});

describe('Hằng số khác của màn Sổ theo dõi bảo quản', () => {
  it('Ô lọc Trạng thái (dự phòng khi APPSTATUS chưa khai): 5 mã theo md — Dự thảo/Chờ duyệt/Đã duyệt/Từ chối/Đã hủy, KHÔNG có Chờ ký/Đã ký', () => {
    expect(PRESERVATION_BOOK_STATUS_OPTIONS.map((o) => o.value)).toEqual([
      'DuThao',
      'ChoDuyet',
      'DaDuyet',
      'TuChoi',
      'DaHuy',
    ]);
    expect(PRESERVATION_BOOK_STATUS_OPTIONS.map((o) => o.label)).toEqual([
      'Dự thảo',
      'Chờ duyệt',
      'Đã duyệt',
      'Từ chối',
      'Đã hủy',
    ]);
  });

  it('Loại kiểm tra: 6 giá trị của đặc tả; mã lạ thì in nguyên mã thay vì để trống', () => {
    expect(getCheckTypeLabel('TUAN')).toBe('Hàng tuần');
    expect(getCheckTypeLabel('DOT_XUAT')).toBe('Đột xuất');
    expect(getCheckTypeLabel('MA_LA')).toBe('MA_LA');
    expect(getCheckTypeLabel(null)).toBe('');
  });

  it('Loại kiểm tra từ danh mục dùng chung được xếp lại theo thứ tự nghiệp vụ, mã lạ xuống cuối', () => {
    const fromDomain = ['DOT_XUAT', 'KHAC', 'NAM', 'NGAY', 'QUY', 'THANG', 'TUAN'].map((value) => ({ value, label: value }));

    expect(sortCheckTypes(fromDomain).map((option) => option.value)).toEqual([
      'NGAY',
      'TUAN',
      'THANG',
      'QUY',
      'NAM',
      'DOT_XUAT',
      'KHAC',
    ]);
  });

  it('Trạng thái sổ: Chưa mở / Đã mở / Đã đóng', () => {
    expect(getLogStatusLabel('chua-mo')).toBe('Chưa mở');
    expect(getLogStatusLabel('da-mo')).toBe('Đã mở');
    expect(getLogStatusLabel('da-dong')).toBe('Đã đóng');
    expect(getLogStatusLabel(undefined)).toBe('');
  });
});

describe('Xếp loại hàng vào cụm theo GOODS_CATEGORY (anh Hà 05/10)', () => {
  const assignments = new Map([
    ['COPY', 'LUONG_THUC'],
    ['M9', 'MUOI'],
    ['X1', 'KHONG_CO'],
  ]);

  it('bảng gán PRESERVATION_CLUSTER thắng quy tắc theo tên (bột mì → Lương thực)', () => {
    expect(clusterOfCategory('bột mì', 'COPY', assignments)).toBe('LUONG_THUC');
    expect(clusterOfCategory('bột mì', ' copy ', assignments)).toBe('LUONG_THUC');
    expect(clusterOfCategory('Muối', 'M9', assignments)).toBe('MUOI');
  });

  it('chưa gán, hoặc gán mã cụm lạ → rơi về xếp theo tên', () => {
    expect(clusterOfCategory('bột mì', 'BM_01', assignments)).toBe('VAT_TU');
    expect(clusterOfCategory('Gạo', 'X1', assignments)).toBe('LUONG_THUC');
    expect(clusterOfCategory('Muối', null, assignments)).toBe('MUOI');
  });


  it('Muối → cụm Muối; Lương thực / Gạo / Thóc → cụm Lương thực; còn lại → Vật tư - thiết bị', () => {
    expect(clusterOfCategory('Muối trắng')).toBe('MUOI');
    expect(clusterOfCategory('MUỐI')).toBe('MUOI');
    expect(clusterOfCategory('Lương thực')).toBe('LUONG_THUC');
    expect(clusterOfCategory('Gạo tẻ')).toBe('LUONG_THUC');
    expect(clusterOfCategory('Thóc')).toBe('LUONG_THUC');
    expect(clusterOfCategory('Vật tư, thiết bị cứu hộ, cứu nạn')).toBe('VAT_TU');
    expect(clusterOfCategory(null)).toBe('VAT_TU');
  });
});

describe('PRESERVATION_LOG_PERMISSION — quyền theo Trạng thái sổ', () => {
  const { canClose, canReopen, canAddLog } = PRESERVATION_LOG_PERMISSION;

  it('Đóng sổ chỉ khi Đã mở', () => {
    expect(canClose({ logStatus: 'da-mo' })).toBeTrue();
    expect(canClose({ logStatus: 'chua-mo' })).toBeFalse();
    expect(canClose({ logStatus: 'da-dong' })).toBeFalse();
    expect(canClose(null)).toBeFalse();
  });

  it('Mở lại chỉ khi Đã đóng VÀ chưa có sổ hiệu lực khác cho cùng lô + mặt hàng (md dòng 49, 147: "ẩn nếu đã có sổ hiệu lực khác")', () => {
    expect(canReopen({ logStatus: 'da-dong' })).toBeTrue();
    expect(canReopen({ logStatus: 'da-dong', reopenBlocked: false })).toBeTrue();
    expect(canReopen({ logStatus: 'da-dong', reopenBlocked: true })).toBeFalse();
    expect(canReopen({ logStatus: 'da-mo' })).toBeFalse();
    expect(canReopen({ logStatus: 'chua-mo', reopenBlocked: false })).toBeFalse();
    expect(canReopen(null)).toBeFalse();
  });

  it('Cờ reopenBlocked do backend chưa trả (null/undefined) thì KHÔNG ẩn nút — backend vẫn chặn khi bấm', () => {
    expect(canReopen({ logStatus: 'da-dong', reopenBlocked: null })).toBeTrue();
    expect(canReopen({ logStatus: 'da-dong', reopenBlocked: undefined })).toBeTrue();
  });

  it('Thêm ghi chép (md dòng 86, 113): CHỈ khi bìa Đã duyệt + sổ Đã mở — Dự thảo, Chờ duyệt, Từ chối, Đã đóng đều không', () => {
    expect(canAddLog({ approvalStatus: 'DaDuyet', logStatus: 'da-mo' })).toBeTrue();
    expect(canAddLog({ approvalStatus: 'DuThao', logStatus: 'chua-mo' })).toBeFalse();
    expect(canAddLog({ approvalStatus: 'DuThao', logStatus: 'da-mo' })).toBeFalse();
    expect(canAddLog({ approvalStatus: 'DaDuyet', logStatus: 'da-dong' })).toBeFalse();
    expect(canAddLog({ approvalStatus: 'DaDuyet', logStatus: 'chua-mo' })).toBeFalse();
    expect(canAddLog({ approvalStatus: 'ChoDuyet', logStatus: 'chua-mo' })).toBeFalse();
    expect(canAddLog({ approvalStatus: 'TuChoi', logStatus: 'chua-mo' })).toBeFalse();
    expect(canAddLog({ logStatus: 'da-mo' })).toBeFalse();
    expect(canAddLog(null)).toBeFalse();
  });
});

describe('toStatusOptions — ô lọc Trạng thái lấy từ danh mục dùng chung APPSTATUS (md dòng 17)', () => {
  /** APPSTATUS dùng mã số 0..4 (xem ánh xạ của báo cáo hợp đồng gạo): 0 Dự thảo, 1 Chờ duyệt, 2 Từ chối, 3 Đã duyệt, 4 Hủy (md QLCL gọi "Đã hủy"). */
  const domain = [
    { value: '0', label: 'Dự thảo (DM)' },
    { value: '1', label: 'Chờ duyệt (DM)' },
    { value: '2', label: 'Từ chối (DM)' },
    { value: '3', label: 'Đã duyệt (DM)' },
    { value: '4', label: 'Hủy' },
  ];

  it('giá trị là mã trạng thái của sổ, nhãn lấy từ danh mục; thứ tự theo md: Dự thảo → Chờ duyệt → Đã duyệt → Từ chối → Đã hủy', () => {
    expect(toStatusOptions(domain)).toEqual([
      { value: 'DuThao', label: 'Dự thảo (DM)' },
      { value: 'ChoDuyet', label: 'Chờ duyệt (DM)' },
      { value: 'DaDuyet', label: 'Đã duyệt (DM)' },
      { value: 'TuChoi', label: 'Từ chối (DM)' },
      { value: 'DaHuy', label: 'Đã hủy' },
    ]);
  });

  it('tester 26/10: danh mục ghi "Hủy" (wording md Báo cáo) → màn QLCL vẫn hiện "Đã hủy" theo md QLCL', () => {
    expect(toStatusOptions(domain).find((option) => option.value === 'DaHuy')?.label).toBe('Đã hủy');
  });

  it('danh mục rỗng (chưa khai/lỗi mạng) → dùng danh sách dự phòng đủ 5 trạng thái, có "Đã hủy"', () => {
    expect(toStatusOptions([])).toEqual(PRESERVATION_BOOK_STATUS_OPTIONS);
  });

  it('danh mục thiếu một mã → mã đó rơi về nhãn dự phòng, các mã khác vẫn lấy nhãn danh mục', () => {
    const withoutCancelled = domain.filter((row) => row.value !== '4');

    const options = toStatusOptions(withoutCancelled);

    expect(options.map((o) => o.value)).toEqual(['DuThao', 'ChoDuyet', 'DaDuyet', 'TuChoi', 'DaHuy']);
    expect(options.find((o) => o.value === 'DaHuy')?.label).toBe('Đã hủy');
    expect(options.find((o) => o.value === 'DaDuyet')?.label).toBe('Đã duyệt (DM)');
  });

  it('mã lạ trong danh mục (vd 9) bị bỏ qua — ô lọc chỉ có trạng thái mà sổ thật sự có', () => {
    const options = toStatusOptions([...domain, { value: '9', label: 'Chờ ký' }]);

    expect(options.map((o) => o.value)).toEqual(['DuThao', 'ChoDuyet', 'DaDuyet', 'TuChoi', 'DaHuy']);
  });

  it('danh mục đã dùng sẵn mã chữ của sổ (DuThao…) thì cũng nhận', () => {
    const options = toStatusOptions([{ value: 'TuChoi', label: 'Bị từ chối' }]);

    expect(options.find((o) => o.value === 'TuChoi')?.label).toBe('Bị từ chối');
  });

  it('nhãn danh mục trống thì dùng nhãn dự phòng (không để dòng chọn rỗng chữ)', () => {
    const options = toStatusOptions([{ value: '0', label: '  ' }]);

    expect(options.find((o) => o.value === 'DuThao')?.label).toBe('Dự thảo');
  });
});

describe('Loại kiểm tra từ STORAGE_CHECK', () => {
  it('nối "Đột xuất" vì danh mục chỉ có 5 kỳ; đã có thì không nối trùng', () => {
    const fromDomain = [
      { value: 'NAM', label: 'Hàng năm' },
      { value: 'NGAY', label: 'Hàng ngày' },
    ];
    expect(withAdhocCheckType(fromDomain).map((option) => option.value)).toEqual(['NAM', 'NGAY', 'DOT_XUAT']);
    expect(withAdhocCheckType([{ value: 'DOT_XUAT', label: 'Đột xuất' }])).toHaveSize(1);
  });
});

describe('Ô Số hợp đồng — mỗi dòng hàng của hợp đồng là một lựa chọn (BA 14/10, câu 16)', () => {
  it('khóa = số HĐ + mã hàng; nhãn kèm tên hàng; bỏ dòng trùng và dòng không có số', () => {
    const options = toContractOptions([
      {
        contractNo: ' HD-01 ',
        goodsId: 22,
        goodsName: 'Thóc tẻ',
        goodsCategoryId: 3,
        summary: 'Mua thóc 2026',
        contractDate: '2026-03-05',
      },
      { contractNo: 'HD-01', goodsId: 23, goodsName: 'Gạo tẻ', goodsCategoryId: 3 },
      { contractNo: 'HD-01', goodsId: 22, goodsName: 'Thóc tẻ (trùng)' },
      { contractNo: 'HD-02', goodsId: null, goodsName: null },
      { contractNo: '  ', goodsId: 9 },
    ]);
    expect(options.map((option) => option.key)).toEqual(['HD-01|22', 'HD-01|23', 'HD-02|']);
    expect(options[0].label).toBe('HD-01 · Thóc tẻ');
    expect(options[0].contractNo).toBe('HD-01');
    expect(options[0].summary).toBe('Mua thóc 2026');
    expect(options[0].contractDate).toBe('2026-03-05');
    expect(options[2].label).toBe('HD-02');
    expect(contractOptionKey('HD-01', 22)).toBe('HD-01|22');
  });

  it('mang theo Năm sản xuất / Xuất xứ / Mùa vụ của dòng hàng để tự điền 3 ô tách ngay khi chọn', () => {
    const [option] = toContractOptions([
      {
        contractNo: 'HD-03',
        goodsId: 5,
        goodsName: 'Gạo hạt dài - tỷ lệ tấm 5% - Đông Xuân - 2026 - xuất xứ trong nước',
        manufactureYear: 2026,
        origin: 'Việt Nam',
        cropSeason: 'Đông Xuân',
      },
    ]);
    expect(option.manufactureYear).toBe(2026);
    expect(option.origin).toBe('Việt Nam');
    expect(option.cropSeason).toBe('Đông Xuân');
  });

  it('mang theo Đơn vị tính + tên Loại hàng để tự điền ô Đơn vị tính và hiện được loại hàng đã hết hiệu lực (tester 16/10)', () => {
    const [option] = toContractOptions([
      { contractNo: 'HD-03', goodsId: 5, goodsName: 'Gạo tẻ', goodsCategoryId: 3, goodsCategoryName: ' Lương thực ', uom: ' kg ' },
    ]);
    expect(option.uom).toBe('kg');
    expect(option.goodsCategoryName).toBe('Lương thực');
    const [bare] = toContractOptions([{ contractNo: 'HD-04', goodsId: 6, goodsName: 'Nhà bạt', uom: '  ' }]);
    expect(bare.uom).toBeNull();
    expect(bare.goodsCategoryName).toBeNull();
  });

  it('hợp đồng nhiều dòng CHƯA gắn mặt hàng: mỗi dòng (theo tên) vẫn là một lựa chọn riêng, dòng trùng tên chỉ giữ một', () => {
    const options = toContractOptions([
      { contractNo: 'HD-05', goodsId: null, goodsName: 'Gạo tẻ' },
      { contractNo: 'HD-05', goodsId: null, goodsName: 'Thóc tẻ' },
      { contractNo: 'HD-05', goodsId: null, goodsName: 'Gạo tẻ' },
    ]);
    expect(options.map((option) => option.label)).toEqual(['HD-05 · Gạo tẻ', 'HD-05 · Thóc tẻ']);
    expect(new Set(options.map((option) => option.key)).size).toBe(2);
  });

  it('dòng thiếu các cột tách thì để null, không undefined', () => {
    const [option] = toContractOptions([{ contractNo: 'HD-04', goodsId: 6, goodsName: 'Nhà bạt' }]);
    expect(option.manufactureYear).toBeNull();
    expect(option.origin).toBeNull();
    expect(option.cropSeason).toBeNull();
    expect(option.contractDate).toBeNull();
    expect(option.summary).toBeNull();
  });
});

describe('Tên hàng theo hợp đồng — chỉ khóa khi tìm được hàng trong danh mục', () => {
  const options = [
    { value: 22, label: 'Thóc tẻ' },
    { value: 23, label: 'Gạo tẻ - Hạt ngắn' },
  ];

  it('khớp theo mã hàng của HĐ', () => {
    expect(resolveContractGoodsId({ goodsId: 23, goodsName: 'Tên khác' }, options)).toBe(23);
  });

  it('mã hàng không có trong danh mục / HĐ không có mã → khớp theo tên (bỏ hoa thường, khoảng trắng)', () => {
    expect(resolveContractGoodsId({ goodsId: 999, goodsName: ' thóc  TẺ ' }, options)).toBe(22);
    expect(resolveContractGoodsId({ goodsId: null, goodsName: 'Gạo tẻ - Hạt ngắn' }, options)).toBe(23);
  });

  it('không khớp được → null để mở ô cho người dùng tự chọn', () => {
    expect(resolveContractGoodsId({ goodsId: 999, goodsName: 'Muối' }, options)).toBeNull();
    expect(resolveContractGoodsId({ goodsId: null, goodsName: null }, options)).toBeNull();
    expect(resolveContractGoodsId(null, options)).toBeNull();
    expect(resolveContractGoodsId({ goodsId: 22 }, [])).toBeNull();
  });
});

describe('Tỷ lệ tấm — tách từ tên hàng hợp đồng (BA TuLV13 chốt 06/10)', () => {
  it('lấy số ngay sau chữ "tấm", kết thúc bằng "%"', () => {
    expect(extractBrokenRatio('Gạo hạt dài - tỷ lệ tấm 15% - Hè - Thu - 2025 - xuất xứ trong nước')).toBe('15%');
    expect(extractBrokenRatio('Gạo hạt ngắn - tỷ lệ tấm 5% - Đông - Xuân - 2025')).toBe('5%');
    expect(extractBrokenRatio('Gạo - TẤM 7,5 %')).toBe('7,5%');
  });

  it('không có cụm "tấm X%" → null (ô để trống, khóa)', () => {
    expect(extractBrokenRatio('Thóc tẻ - hạt dài - thu hoạch vụ đông xuân - năm 2026')).toBeNull();
    expect(extractBrokenRatio('Gạo tấm loại 1')).toBeNull();
    expect(extractBrokenRatio(null)).toBeNull();
  });
});

describe('Mở lại sổ — tìm dòng hợp đồng đã chọn', () => {
  const options = [
    { key: 'HD-01|22', label: 'HD-01 · Thóc tẻ', contractNo: 'HD-01', goodsId: 22 },
    { key: 'HD-02|', label: 'HD-02 · Gạo - tỷ lệ tấm 15%', contractNo: 'HD-02', goodsId: null },
  ];

  it('khớp đúng khóa', () => {
    expect(matchContractLine(options, 'HD-01|22')?.key).toBe('HD-01|22');
  });

  it('HĐ không có mã hàng mà sổ đã tự chọn Tên hàng → về dòng không mã của cùng HĐ', () => {
    expect(matchContractLine(options, 'HD-02|9')?.key).toBe('HD-02|');
  });

  it('không có dòng nào khớp → null', () => {
    expect(matchContractLine(options, 'HD-01|9')).toBeNull();
    expect(matchContractLine(options, null)).toBeNull();
  });
});
