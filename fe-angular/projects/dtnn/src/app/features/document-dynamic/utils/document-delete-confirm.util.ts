import type { TranslateService } from '@ngx-translate/core';

/** Tiêu đề hộp xác nhận xóa chứng từ — dùng chung cho màn danh sách và màn chi tiết. */
export const DELETE_CONFIRM_TITLE_KEY = 'documentList.confirm.deleteTitle';

const DEFAULT_DOC_NAME = 'chứng từ';

/**
 * Nội dung hộp xác nhận xóa, cùng một câu ở danh sách và chi tiết: "Bạn có chắc chắn muốn xóa {tên loại chứng từ} số {số}?".
 * Chưa có số chứng từ thì bỏ phần "số …". Tên loại chứng từ viết thường để nằm giữa câu.
 */
export function deleteConfirmDescription(
  translate: TranslateService,
  docTypeName: string | null | undefined,
  docNo: string | null | undefined,
): string {
  const docName = (docTypeName?.trim() || DEFAULT_DOC_NAME).toLocaleLowerCase('vi');
  const no = docNo?.trim();
  return no
    ? translate.instant('documentList.confirm.deleteDescription', { docName, name: no })
    : translate.instant('documentList.confirm.deleteDescriptionNoNumber', { docName });
}
