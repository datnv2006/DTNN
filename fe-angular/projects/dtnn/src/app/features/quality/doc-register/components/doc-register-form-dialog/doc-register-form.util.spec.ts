import { DOC_REGISTER_SAVED_TEXT_CODE, DOC_REGISTER_SAVED_TEXT_ID } from '../../constants/doc-register.const';
import type { DocRegisterRecord } from '../../dto/doc-register.dto';
import {
  type DocRegisterAttachmentRow,
  attachmentRowsFromRecord,
  buildDocRegisterRequest,
  emptyFormValue,
  formSnapshot,
  formValueFromRecord,
  hasAttachmentError,
  hasUploadingRow,
  isDraftAttachmentRow,
  isUsableAttachmentRow,
  newAttachmentRow,
} from './doc-register-form.util';

const row = (patch: Partial<DocRegisterAttachmentRow> = {}): DocRegisterAttachmentRow => ({
  ...newAttachmentRow('ATT-1'),
  ...patch,
});

/** Dòng đã có tệp đã upload. */
const uploaded = (documentId: number, documentName = ''): DocRegisterAttachmentRow =>
  row({ key: `ATT-${documentId}`, documentId, documentName, fileId: documentId * 10, fileName: `tep-${documentId}.pdf` });

describe('Nút Lưu chỉ bật khi form có thay đổi (md dòng 100)', () => {
  const baseline = () => ({ ...emptyFormValue(), contractNo: 'HD01', docNo: 'CT-01', docDate: new Date(2026, 5, 10) });

  it('form y như lúc mở thì ảnh chụp giống nhau — Lưu vẫn tắt', () => {
    expect(formSnapshot(baseline(), [uploaded(5, 'Bản scan')])).toBe(formSnapshot(baseline(), [uploaded(5, 'Bản scan')]));
  });

  it('đổi bất kỳ ô nào thì ảnh chụp khác — Lưu bật', () => {
    const before = formSnapshot(baseline(), []);

    expect(formSnapshot({ ...baseline(), docNo: 'CT-02' }, [])).not.toBe(before);
    expect(formSnapshot({ ...baseline(), docDate: new Date(2026, 5, 11) }, [])).not.toBe(before);
    expect(formSnapshot({ ...baseline(), goodsCategoryId: 3 }, [])).not.toBe(before);
    expect(formSnapshot({ ...baseline(), inspectedQty: 1040 }, [])).not.toBe(before);
  });

  it('sửa rồi gõ lại đúng giá trị cũ thì quay về như ban đầu — Lưu tắt lại', () => {
    const before = formSnapshot(baseline(), []);
    const changed = { ...baseline(), docNo: 'CT-99' };

    expect(formSnapshot(changed, [])).not.toBe(before);
    expect(formSnapshot({ ...changed, docNo: 'CT-01' }, [])).toBe(before);
  });

  it('khoảng trắng thừa và ô chỉ có khoảng trắng không tính là thay đổi', () => {
    const before = formSnapshot(baseline(), []);

    expect(formSnapshot({ ...baseline(), docNo: '  CT-01  ' }, [])).toBe(before);
    expect(formSnapshot({ ...baseline(), note: '   ', bidPackage: ' ' }, [])).toBe(before);
  });

  it('thêm / bớt / đổi tệp hoặc đổi Tên tài liệu là thay đổi', () => {
    const before = formSnapshot(baseline(), [uploaded(5, 'Bản scan')]);

    expect(formSnapshot(baseline(), [uploaded(5, 'Bản scan'), uploaded(6)])).not.toBe(before);
    expect(formSnapshot(baseline(), [])).not.toBe(before);
    expect(formSnapshot(baseline(), [uploaded(7, 'Bản scan')])).not.toBe(before);
    expect(formSnapshot(baseline(), [uploaded(5, 'Bản scan mới')])).not.toBe(before);
  });

  it('thêm dòng trống / dòng dở dang (chưa có tệp) không làm form "đã thay đổi"', () => {
    const before = formSnapshot(baseline(), [uploaded(5)]);

    expect(formSnapshot(baseline(), [uploaded(5), row({ key: 'ATT-9' })])).toBe(before);
    expect(formSnapshot(baseline(), [uploaded(5), row({ key: 'ATT-9', documentName: 'chưa chọn tệp' })])).toBe(before);
  });
});

describe('Bảng "File tài liệu đính kèm" — lỗi inline "Vui lòng nhập: File tài liệu đính kèm" (md dòng 97)', () => {
  it('chưa có dòng nào, hoặc chỉ có dòng trống thì báo lỗi', () => {
    expect(hasAttachmentError([])).toBeTrue();
    expect(hasAttachmentError([row()])).toBeTrue();
  });

  it('có ít nhất một dòng đã có tệp thì hợp lệ', () => {
    expect(hasAttachmentError([uploaded(5)])).toBeFalse();
    expect(hasAttachmentError([uploaded(5), row({ key: 'ATT-2' })])).toBeFalse();
  });

  it('còn dòng đã nhập tên mà chưa chọn tệp thì báo lỗi — không bỏ qua lặng lẽ', () => {
    expect(hasAttachmentError([uploaded(5), row({ key: 'ATT-2', documentName: 'Tờ khai' })])).toBeTrue();
  });

  it('chỉ nhập tên mà chưa chọn tệp là dòng dở dang, không phải dòng dùng được', () => {
    const draft = row({ documentName: 'Tờ khai' });

    expect(isDraftAttachmentRow(draft)).toBeTrue();
    expect(isUsableAttachmentRow(draft)).toBeFalse();
    expect(isDraftAttachmentRow(row())).toBeFalse();
    expect(isDraftAttachmentRow(uploaded(5, 'Tờ khai'))).toBeFalse();
  });

  it('dòng đang upload chưa phải dòng dở dang (nút Lưu đã bị khóa trong lúc đó)', () => {
    const uploading = row({ documentName: 'Tờ khai', uploading: true });

    expect(isDraftAttachmentRow(uploading)).toBeFalse();
    expect(hasUploadingRow([uploaded(5), uploading])).toBeTrue();
    expect(hasUploadingRow([uploaded(5)])).toBeFalse();
  });
});

describe('Body Thêm / Sửa gửi lên backend', () => {
  const value = () => ({
    ...emptyFormValue(),
    contractNo: ' HD2600115386 ',
    docTypeCode: 'CTGD',
    docNo: '  26C01GND04453-01  ',
    docDate: new Date(2026, 5, 10),
    warehouseId: 4,
    goodsCategoryId: 1,
    goodsId: 11,
    inspectedQty: 1040,
    inspectionOrg: 'Vinacontrol Hải Phòng',
    physSampleDate: new Date(2026, 5, 3),
    physResultDate: new Date(2026, 5, 10),
    note: '   ',
    bidPackage: ' Gói thầu 10 ',
  });

  it('cắt khoảng trắng, ô trống thành null, ngày thành yyyy-MM-dd', () => {
    const request = buildDocRegisterRequest(null, value(), [uploaded(5, 'Bản scan')]);

    expect(request).toEqual(
      jasmine.objectContaining({
        contractNo: 'HD2600115386',
        docTypeCode: 'CTGD',
        docNo: '26C01GND04453-01',
        docDate: '2026-06-10',
        warehouseId: 4,
        goodsCategoryId: 1,
        goodsId: 11,
        inspectedQty: 1040,
        supplierId: null,
        inspectionOrg: 'Vinacontrol Hải Phòng',
        testOrg: null,
        physSampleDate: '2026-06-03',
        physResultDate: '2026-06-10',
        foodSafetySampleDate: null,
        reportDate: null,
        bidPackage: 'Gói thầu 10',
        note: null,
        description: null,
      }),
    );
  });

  it('KHÔNG gửi trường backend tự quyết (Chi cục, Ngày ký hợp đồng, Trạng thái, tên tra cứu, audit)', () => {
    const request = buildDocRegisterRequest(null, value(), [uploaded(5)]) as unknown as Record<string, unknown>;

    for (const key of ['orgUnitId', 'orgUnitName', 'contractSignDate', 'status', 'docTypeName', 'createdBy', 'createdAt']) {
      expect(key in request).toBeFalse();
    }
  });

  it('thêm mới không có id; sửa mang id của bản ghi', () => {
    expect(buildDocRegisterRequest(null, value(), [uploaded(5)]).id).toBeUndefined();
    expect(buildDocRegisterRequest(undefined, value(), [uploaded(5)]).id).toBeUndefined();
    expect(buildDocRegisterRequest(42, value(), [uploaded(5)]).id).toBe(42);
  });

  it('chỉ gửi dòng đã có tệp, đúng thứ tự dòng; Tên tài liệu trống gửi null để backend giữ tên lúc upload', () => {
    const request = buildDocRegisterRequest(42, value(), [
      uploaded(5, ' Bản scan '),
      row({ key: 'ATT-2' }),
      row({ key: 'ATT-3', documentName: 'dở dang' }),
      uploaded(6),
    ]);

    expect(request.attachments).toEqual([
      { documentId: 5, documentName: 'Bản scan' },
      { documentId: 6, documentName: null },
    ]);
  });

  it('số lượng không phải số hữu hạn thì gửi null', () => {
    expect(buildDocRegisterRequest(null, { ...value(), inspectedQty: Number.NaN }, [uploaded(5)]).inspectedQty).toBeNull();
    expect(buildDocRegisterRequest(null, { ...value(), inspectedQty: null }, [uploaded(5)]).inspectedQty).toBeNull();
  });
});

describe('Nạp bản ghi đã lưu vào form', () => {
  const record: DocRegisterRecord = {
    id: 7,
    contractNo: 'HD01',
    docTypeCode: 'CTGD',
    docNo: 'CT-01',
    docDate: '2026-06-10',
    warehouseId: 4,
    goodsCategoryId: 1,
    goodsId: 11,
    inspectedQty: 1040,
    inspectionOrg: 'Vinacontrol',
    physSampleDate: '2026-06-03',
    note: 'Ký hiệu mẫu không khớp',
    attachments: [
      { documentId: 5, documentName: 'Bản scan', fileId: 50, fileName: 'a.pdf' },
      { documentId: 6, documentName: null, fileId: 60, fileName: 'b.pdf' },
    ],
  };

  it('ngày chuỗi ISO thành Date cho ô lịch; ô thiếu giá trị thành chuỗi rỗng / null', () => {
    const value = formValueFromRecord(record);

    expect(value.docDate).toEqual(new Date(2026, 5, 10));
    expect(value.physSampleDate).toEqual(new Date(2026, 5, 3));
    expect(value.physResultDate).toBeNull();
    expect(value.inspectedQty).toBe(1040);
    expect(value.note).toBe('Ký hiệu mẫu không khớp');
    expect(value.bidPackage).toBe('');
    expect(value.testOrg).toBeNull();
  });

  it('nạp rồi gửi lại nguyên xi thì body đúng dữ liệu đã lưu (sửa mà không đụng ô nào không làm mất gì)', () => {
    const rows = attachmentRowsFromRecord(record.attachments, () => 'K');
    const request = buildDocRegisterRequest(record.id, formValueFromRecord(record), rows);

    expect(request).toEqual(
      jasmine.objectContaining({ id: 7, contractNo: 'HD01', docDate: '2026-06-10', goodsId: 11, inspectedQty: 1040 }),
    );
    expect(request.attachments).toEqual([
      { documentId: 5, documentName: 'Bản scan' },
      { documentId: 6, documentName: 'b.pdf' },
    ]);
  });

  it('tệp đã lưu thành dòng của bảng: Tên tài liệu trống lấy tên tệp; dòng đã lưu không phải "mới upload"', () => {
    let seq = 0;
    const rows = attachmentRowsFromRecord(record.attachments, () => `ATT-${++seq}`);

    expect(rows.map((item) => item.key)).toEqual(['ATT-1', 'ATT-2']);
    expect(rows[1].documentName).toBe('b.pdf');
    expect(rows.every((item) => !item.fresh && !item.uploading)).toBeTrue();
    expect(rows.every(isUsableAttachmentRow)).toBeTrue();
  });

  it('bản ghi chưa có tệp (hoặc chưa nạp tệp) thì bảng rỗng', () => {
    expect(attachmentRowsFromRecord(undefined, () => 'K')).toEqual([]);
    expect(attachmentRowsFromRecord([], () => 'K')).toEqual([]);
  });

  it('mở bản ghi cũ rồi chưa sửa gì thì ảnh chụp bằng đúng ảnh chụp ban đầu', () => {
    const rows = attachmentRowsFromRecord(record.attachments, () => 'K');
    const opened = formSnapshot(formValueFromRecord(record), rows);

    expect(formSnapshot(formValueFromRecord(record), attachmentRowsFromRecord(record.attachments, () => 'K2'))).toBe(opened);
  });
});

describe('Bản ghi nhập từ file có ô danh mục chỉ là CHỮ (không khớp danh mục)', () => {
  const imported = {
    id: 7,
    docTypeCode: null,
    docTypeName: 'Phiếu lạ',
    warehouseId: null,
    warehouseName: 'ĐK8.KV1 - Kho Phúc Yên',
    goodsCategoryId: 1,
    goodsCategoryName: 'Lương thực',
    goodsId: null,
    goodsName: 'Gạo lạ',
    supplierId: null,
    supplierName: null,
  } as unknown as DocRegisterRecord;

  it('mở Xem/Sửa: ô chỉ có chữ chọn sẵn lựa chọn "chữ đã lưu"; ô có khóa giữ khóa; ô trống vẫn trống', () => {
    const value = formValueFromRecord(imported);

    expect(value.docTypeCode).toBe(DOC_REGISTER_SAVED_TEXT_CODE);
    expect(value.warehouseId).toBe(DOC_REGISTER_SAVED_TEXT_ID);
    expect(value.goodsCategoryId).toBe(1);
    expect(value.goodsId).toBe(DOC_REGISTER_SAVED_TEXT_ID);
    expect(value.supplierId).toBeNull();
  });

  it('Lưu giữ nguyên chữ: gửi khóa null + chữ đã lưu; chọn giá trị danh mục thì gửi khóa, không gửi chữ', () => {
    const kept = buildDocRegisterRequest(7, formValueFromRecord(imported), [uploaded(5)], imported);
    expect(kept.docTypeCode).toBeNull();
    expect(kept.docTypeName).toBe('Phiếu lạ');
    expect(kept.warehouseId).toBeNull();
    expect(kept.warehouseName).toBe('ĐK8.KV1 - Kho Phúc Yên');
    expect(kept.goodsCategoryId).toBe(1);
    expect(kept.goodsCategoryName).toBeUndefined();
    expect(kept.goodsName).toBe('Gạo lạ');

    const chosen = buildDocRegisterRequest(
      7,
      { ...formValueFromRecord(imported), docTypeCode: 'CTGD', warehouseId: 4 },
      [uploaded(5)],
      imported,
    );
    expect(chosen.docTypeCode).toBe('CTGD');
    expect(chosen.docTypeName).toBeUndefined();
    expect(chosen.warehouseId).toBe(4);
    expect(chosen.warehouseName).toBeUndefined();
  });
});
