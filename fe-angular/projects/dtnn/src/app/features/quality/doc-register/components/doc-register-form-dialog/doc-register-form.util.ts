import { fromApiDate, toApiDate } from '@utils/format-date';
import { DOC_REGISTER_SAVED_TEXT_CODE, DOC_REGISTER_SAVED_TEXT_ID } from '../../constants/doc-register.const';
import type {
  DocRegisterAttachment,
  DocRegisterAttachmentRequest,
  DocRegisterRecord,
  DocRegisterRequest,
} from '../../dto/doc-register.dto';

/**
 * Giá trị các ô của form Thêm/Sửa/Xem chứng thư — đúng kiểu `getRawValue()` của form: ô chữ có thể `null`, ngày là
 * `Date`. Gom về một kiểu để so sánh "có thay đổi chưa" và dựng body gửi lên đi chung một đường chuẩn hóa.
 */
export interface DocRegisterFormValue {
  contractNo: string | null;
  docTypeCode: string | null;
  docNo: string | null;
  docDate: Date | null;
  warehouseId: number | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  inspectedQty: number | null;
  supplierId: number | null;
  inspectionOrg: string | null;
  testOrg: string | null;
  inspectionPlace: string | null;
  physSampleDate: Date | null;
  physResultDate: Date | null;
  foodSafetySampleDate: Date | null;
  foodSafetyResultDate: Date | null;
  reportDate: Date | null;
  bidPackage: string | null;
  note: string | null;
  description: string | null;
}

/** Một dòng bảng "File tài liệu đính kèm" trên form. */
export interface DocRegisterAttachmentRow {
  /** Khóa riêng của dòng trên giao diện — dòng mới chưa có `documentId` nên không dùng `documentId` làm khóa. */
  key: string;
  /** Id DOCUMENT đã upload; `null` = chưa chọn tệp. */
  documentId: number | null;
  /** Tên tài liệu (ô nhập tay). */
  documentName: string;
  fileId: number | null;
  fileName: string;
  /** Đang upload tệp của dòng này. */
  uploading: boolean;
  /**
   * DOCUMENT vừa upload trong lần mở popup này và CHƯA gắn vào chứng thư. Bỏ dòng, đổi tệp hoặc đóng popup mà chưa
   * lưu thì phải xóa — không thì để lại tài liệu mồ côi trong kho.
   */
  fresh: boolean;
}

/** Ô trống: chuỗi rỗng cho ô chữ, `null` cho select/ngày/số. */
export const emptyFormValue = (): DocRegisterFormValue => ({
  contractNo: null,
  docTypeCode: null,
  docNo: '',
  docDate: null,
  warehouseId: null,
  goodsCategoryId: null,
  goodsId: null,
  inspectedQty: null,
  supplierId: null,
  inspectionOrg: null,
  testOrg: null,
  inspectionPlace: '',
  physSampleDate: null,
  physResultDate: null,
  foodSafetySampleDate: null,
  foodSafetyResultDate: null,
  reportDate: null,
  bidPackage: '',
  note: '',
  description: '',
});

const textOrNull = (value: string | null | undefined): string | null => {
  const trimmed = (value ?? '').trim();
  return trimmed.length > 0 ? trimmed : null;
};

const numberOrNull = (value: number | string | null | undefined): number | null => {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const numeric = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(numeric) ? numeric : null;
};

/** Khóa của ô danh mục; bản ghi chỉ có CHỮ (nhập từ file) thì là giá trị giả trỏ tới lựa chọn "chữ đã lưu". */
const keyOrSavedText = <T>(key: T | null | undefined, text: string | null | undefined, sentinel: T): T | null =>
  key ?? (textOrNull(text) ? sentinel : null);

/** Bản ghi đã lưu → giá trị các ô của form (ngày chuỗi ISO → `Date` cho ô lịch). */
export const formValueFromRecord = (record: DocRegisterRecord): DocRegisterFormValue => ({
  contractNo: record.contractNo ?? null,
  docTypeCode: keyOrSavedText(record.docTypeCode, record.docTypeName, DOC_REGISTER_SAVED_TEXT_CODE),
  docNo: record.docNo ?? '',
  docDate: fromApiDate(record.docDate),
  warehouseId: keyOrSavedText(record.warehouseId, record.warehouseName, DOC_REGISTER_SAVED_TEXT_ID),
  goodsCategoryId: keyOrSavedText(record.goodsCategoryId, record.goodsCategoryName, DOC_REGISTER_SAVED_TEXT_ID),
  goodsId: keyOrSavedText(record.goodsId, record.goodsName, DOC_REGISTER_SAVED_TEXT_ID),
  inspectedQty: numberOrNull(record.inspectedQty),
  supplierId: keyOrSavedText(record.supplierId, record.supplierName, DOC_REGISTER_SAVED_TEXT_ID),
  inspectionOrg: record.inspectionOrg ?? null,
  testOrg: record.testOrg ?? null,
  inspectionPlace: record.inspectionPlace ?? '',
  physSampleDate: fromApiDate(record.physSampleDate),
  physResultDate: fromApiDate(record.physResultDate),
  foodSafetySampleDate: fromApiDate(record.foodSafetySampleDate),
  foodSafetyResultDate: fromApiDate(record.foodSafetyResultDate),
  reportDate: fromApiDate(record.reportDate),
  bidPackage: record.bidPackage ?? '',
  note: record.note ?? '',
  description: record.description ?? '',
});

/** Dòng trống để người dùng nhập — chưa có tên, chưa có tệp. */
export const newAttachmentRow = (key: string): DocRegisterAttachmentRow => ({
  key,
  documentId: null,
  documentName: '',
  fileId: null,
  fileName: '',
  uploading: false,
  fresh: false,
});

/** Tệp đã lưu của bản ghi → các dòng bảng. Tên tài liệu trống thì lấy tên tệp để ô không hiện trống. */
export const attachmentRowsFromRecord = (
  attachments: readonly DocRegisterAttachment[] | null | undefined,
  nextKey: () => string,
): DocRegisterAttachmentRow[] =>
  (attachments ?? []).map((attachment) => ({
    key: nextKey(),
    documentId: attachment.documentId,
    documentName: attachment.documentName ?? attachment.fileName ?? '',
    fileId: attachment.fileId ?? null,
    fileName: attachment.fileName ?? '',
    uploading: false,
    fresh: false,
  }));

/** Dòng đã có tệp — loại dòng DUY NHẤT lưu được. */
export const isUsableAttachmentRow = (row: DocRegisterAttachmentRow): boolean => row.documentId != null;

/**
 * Dòng dở dang: đã nhập tên mà chưa chọn tệp. Không lưu được nhưng cũng không được bỏ qua lặng lẽ (người dùng tưởng đã
 * đính kèm). Dòng trống hẳn thì không tính — coi như chưa dùng, bỏ qua khi lưu.
 */
export const isDraftAttachmentRow = (row: DocRegisterAttachmentRow): boolean =>
  row.documentId == null && !row.uploading && row.documentName.trim().length > 0;

/**
 * Lỗi inline "Vui lòng nhập: File tài liệu đính kèm" (md dòng 97): chưa có dòng nào đủ tệp, hoặc còn dòng dở dang.
 * Dòng đang upload chưa tính — nút Lưu đã bị khóa trong lúc đó.
 */
export const hasAttachmentError = (rows: readonly DocRegisterAttachmentRow[]): boolean =>
  !rows.some(isUsableAttachmentRow) || rows.some(isDraftAttachmentRow);

export const hasUploadingRow = (rows: readonly DocRegisterAttachmentRow[]): boolean =>
  rows.some((row) => row.uploading);

type DocRegisterRequestFields = Omit<DocRegisterRequest, 'id' | 'attachments'>;

/** Chữ đã lưu của các ô danh mục không có khóa — lấy từ bản ghi đang sửa. */
export type DocRegisterSavedTexts = Pick<
  DocRegisterRecord,
  'docTypeName' | 'warehouseName' | 'goodsCategoryName' | 'goodsName' | 'supplierName'
>;

/** Ô đang chọn lựa chọn "chữ đã lưu" → khóa `null` + chữ đó; chọn giá trị danh mục → khóa, không gửi chữ. */
const keyAndText = <T>(
  value: T | null,
  sentinel: T,
  text: string | null | undefined,
): { key: T | null; text: string | null } =>
  value === sentinel ? { key: null, text: textOrNull(text) } : { key: value ?? null, text: null };

/** Các ô của form → trường của body: cắt khoảng trắng, ô trống thành `null`, ngày thành `yyyy-MM-dd`. */
const toRequestFields = (value: DocRegisterFormValue, saved?: DocRegisterSavedTexts): DocRegisterRequestFields => {
  const docType = keyAndText(textOrNull(value.docTypeCode), DOC_REGISTER_SAVED_TEXT_CODE, saved?.docTypeName);
  const warehouse = keyAndText(value.warehouseId, DOC_REGISTER_SAVED_TEXT_ID, saved?.warehouseName);
  const category = keyAndText(value.goodsCategoryId, DOC_REGISTER_SAVED_TEXT_ID, saved?.goodsCategoryName);
  const goods = keyAndText(value.goodsId, DOC_REGISTER_SAVED_TEXT_ID, saved?.goodsName);
  const supplier = keyAndText(value.supplierId, DOC_REGISTER_SAVED_TEXT_ID, saved?.supplierName);
  return {
    contractNo: textOrNull(value.contractNo),
    docTypeCode: docType.key,
    docNo: textOrNull(value.docNo),
    docDate: toApiDate(value.docDate),
    warehouseId: warehouse.key,
    goodsCategoryId: category.key,
    goodsId: goods.key,
    inspectedQty: numberOrNull(value.inspectedQty),
    supplierId: supplier.key,
    inspectionOrg: textOrNull(value.inspectionOrg),
    testOrg: textOrNull(value.testOrg),
    inspectionPlace: textOrNull(value.inspectionPlace),
    physSampleDate: toApiDate(value.physSampleDate),
    physResultDate: toApiDate(value.physResultDate),
    foodSafetySampleDate: toApiDate(value.foodSafetySampleDate),
    foodSafetyResultDate: toApiDate(value.foodSafetyResultDate),
    reportDate: toApiDate(value.reportDate),
    bidPackage: textOrNull(value.bidPackage),
    note: textOrNull(value.note),
    description: textOrNull(value.description),
    // Chữ chỉ gửi khi giữ nguyên chữ đã lưu — form không gửi tên tra cứu trong trường hợp thường.
    ...(docType.text ? { docTypeName: docType.text } : {}),
    ...(warehouse.text ? { warehouseName: warehouse.text } : {}),
    ...(category.text ? { goodsCategoryName: category.text } : {}),
    ...(goods.text ? { goodsName: goods.text } : {}),
    ...(supplier.text ? { supplierName: supplier.text } : {}),
  };
};

/**
 * Ảnh chụp trạng thái form để biết "có thay đổi so với giá trị ban đầu chưa" (md dòng 100: nút Lưu chỉ bật khi có
 * thay đổi — gõ rồi sửa lại giống cũ thì tắt lại). Chuẩn hóa như lúc gửi nên thêm/bớt khoảng trắng thừa không tính là
 * thay đổi; dòng đính kèm chỉ tính dòng đã có tệp (dòng trống không đổi gì).
 */
export const formSnapshot = (value: DocRegisterFormValue, rows: readonly DocRegisterAttachmentRow[]): string =>
  JSON.stringify({
    ...toRequestFields(value),
    attachments: rows.filter(isUsableAttachmentRow).map((row) => [row.documentId, row.documentName.trim()]),
  });

/**
 * Body thêm/sửa. Chỉ gửi dòng đã có tệp; Tên tài liệu trống thì gửi `null` để backend giữ tên lúc upload (tên tệp).
 * Sửa gửi ĐÚNG danh sách tài liệu còn lại — backend gỡ và xóa tài liệu không còn trong danh sách.
 */
export const buildDocRegisterRequest = (
  id: number | null | undefined,
  value: DocRegisterFormValue,
  rows: readonly DocRegisterAttachmentRow[],
  saved?: DocRegisterSavedTexts,
): DocRegisterRequest => {
  const attachments: DocRegisterAttachmentRequest[] = [];
  for (const row of rows) {
    if (row.documentId != null) {
      attachments.push({ documentId: row.documentId, documentName: textOrNull(row.documentName) });
    }
  }
  return { id: id ?? undefined, ...toRequestFields(value, saved), attachments };
};
