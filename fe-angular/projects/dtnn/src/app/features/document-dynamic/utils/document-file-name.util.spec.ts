import { approvesWithoutPin, documentFileName, exportListFileName, fileExtensionOf, isSerialVoucher, serialFileName } from './document-file-name.util';

describe('document-file-name.util', () => {
  describe('exportListFileName', () => {
    // Tháng của Date đếm từ 0: new Date(2026, 9, 5) là 05/10/2026 giờ địa phương.
    const today = new Date(2026, 9, 5);

    it('DANH-SACH-<TÊN KHÔNG DẤU, IN HOA, NỐI BẰNG GẠCH NGANG>-<YYYY-MM-DD>.xlsx', () => {
      expect(exportListFileName('Lệnh nhập kho', today)).toBe('DANH-SACH-LENH-NHAP-KHO-2026-10-05.xlsx');
      expect(exportListFileName('Biên bản giao nhận (vật tư)', today)).toBe(
        'DANH-SACH-BIEN-BAN-GIAO-NHAN-VAT-TU-2026-10-05.xlsx',
      );
    });

    it('xử lý chữ đ/Đ vì NFD không tách được', () => {
      expect(exportListFileName('Đấu thầu', today)).toBe('DANH-SACH-DAU-THAU-2026-10-05.xlsx');
      expect(exportListFileName('điều chuyển', today)).toBe('DANH-SACH-DIEU-CHUYEN-2026-10-05.xlsx');
    });

    it('không có tên thì dùng tên chung', () => {
      expect(exportListFileName(undefined, today)).toBe('DANH-SACH-CHUNG-TU-2026-10-05.xlsx');
      expect(exportListFileName(null, today)).toBe('DANH-SACH-CHUNG-TU-2026-10-05.xlsx');
      expect(exportListFileName('   ', today)).toBe('DANH-SACH-CHUNG-TU-2026-10-05.xlsx');
      expect(exportListFileName('()', today)).toBe('DANH-SACH-CHUNG-TU-2026-10-05.xlsx');
    });

    it('ngày theo giờ địa phương và đệm số 0 — không lệch ngày như toISOString() (UTC) lúc sáng sớm', () => {
      expect(exportListFileName('Lệnh nhập kho', new Date(2026, 0, 3, 0, 30))).toBe(
        'DANH-SACH-LENH-NHAP-KHO-2026-01-03.xlsx',
      );
    });

    it('không truyền ngày thì lấy ngày hôm nay', () => {
      expect(exportListFileName('Lệnh nhập kho')).toMatch(/^DANH-SACH-LENH-NHAP-KHO-\d{4}-\d{2}-\d{2}\.xlsx$/);
    });

    it('withDate = false bỏ phần ngày (md 08 QLCL)', () => {
      expect(exportListFileName('Biên bản đối chiếu các chỉ tiêu chất lượng', today, false)).toBe(
        'DANH-SACH-BIEN-BAN-DOI-CHIEU-CAC-CHI-TIEU-CHAT-LUONG.xlsx',
      );
    });
  });

  describe('fileExtensionOf', () => {
    it('đuôi tệp theo loại nội dung BE trả về', () => {
      expect(fileExtensionOf('application/pdf')).toBe('pdf');
      expect(fileExtensionOf('application/vnd.openxmlformats-officedocument.wordprocessingml.document')).toBe('docx');
      expect(fileExtensionOf('application/msword')).toBe('doc');
    });

    it('bỏ phần tham số và không phân biệt hoa thường', () => {
      expect(fileExtensionOf('Application/PDF; charset=UTF-8')).toBe('pdf');
    });

    it('loại lạ hoặc rỗng rơi về pdf — định dạng xuất mặc định của mẫu in', () => {
      expect(fileExtensionOf('application/octet-stream')).toBe('pdf');
      expect(fileExtensionOf('')).toBe('pdf');
      expect(fileExtensionOf(undefined)).toBe('pdf');
    });
  });

  describe('documentFileName', () => {
    it('ghép tên gốc với đuôi theo loại nội dung', () => {
      expect(documentFileName('LNK-0001', 'application/pdf')).toBe('LNK-0001.pdf');
      expect(
        documentFileName('LNK-0001', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'),
      ).toBe('LNK-0001.docx');
    });

    it('thay ký tự không hợp lệ trong tên tệp bằng gạch dưới', () => {
      expect(documentFileName('LNK/0001:A', 'application/pdf')).toBe('LNK_0001_A.pdf');
    });

    it('tên gốc rỗng thì dùng tên chung', () => {
      expect(documentFileName('  ', 'application/pdf')).toBe('chung-tu.pdf');
    });
  });
});

describe('serialFileName / isSerialVoucher — tải serial của phiếu Xuất hàng theo serial (md xuat-hang-theo-serial.md:57)', () => {
  it('tên tệp là serial-{số phiếu serial}.xlsx, dấu "/" đổi thành "-"', () => {
    expect(serialFileName('01/2026/XTT-CCDTST')).toBe('serial-01-2026-XTT-CCDTST.xlsx');
    expect(serialFileName('  ')).toBe('serial-phieu.xlsx');
  });

  it('chỉ XHTT tải file serial', () => {
    expect(isSerialVoucher('XHTT')).toBeTrue();
    expect(isSerialVoucher('xhtt')).toBeTrue();
    expect(isSerialVoucher('PXK')).toBeFalse();
    expect(isSerialVoucher(null)).toBeFalse();
  });
});

describe('approvesWithoutPin — BCKQ chiều xuất phê duyệt không ký số (md bao-cao-ket-qua.md §5, checklist 8.3)', () => {
  it('chỉ Báo cáo kết quả chiều xuất', () => {
    expect(approvesWithoutPin('export', 'BCKQ')).toBeTrue();
    expect(approvesWithoutPin('EXPORT', 'bckq')).toBeTrue();
  });

  it('chiều nhập và chứng từ khác vẫn ký số', () => {
    expect(approvesWithoutPin('import', 'BCKQ')).toBeFalse();
    expect(approvesWithoutPin('export', 'PXK')).toBeFalse();
    expect(approvesWithoutPin(null, 'BCKQ')).toBeFalse();
    expect(approvesWithoutPin('export', null)).toBeFalse();
  });
});
