import type { TranslateService } from '@ngx-translate/core';
import { DELETE_CONFIRM_TITLE_KEY, deleteConfirmDescription } from './document-delete-confirm.util';

/** Bản dịch tối giản đủ để kiểm tra khoá và tham số nào được dùng. */
const translate = {
  instant: (key: string, params: Record<string, string> = {}) => `${key}|${JSON.stringify(params)}`,
} as unknown as TranslateService;

describe('document-delete-confirm.util', () => {
  it('tiêu đề dùng chung một khoá cho danh sách và chi tiết', () => {
    expect(DELETE_CONFIRM_TITLE_KEY).toBe('documentList.confirm.deleteTitle');
  });

  it('có số chứng từ: nêu tên loại chứng từ (viết thường) và số', () => {
    expect(deleteConfirmDescription(translate, 'Quyết định nhập hàng', ' 215/QĐ-TCDT ')).toBe(
      'documentList.confirm.deleteDescription|{"docName":"quyết định nhập hàng","name":"215/QĐ-TCDT"}',
    );
  });

  it('chưa có số hoặc tên: bỏ phần số, tên mặc định là "chứng từ"', () => {
    expect(deleteConfirmDescription(translate, 'Quyết định nhập hàng', '')).toBe(
      'documentList.confirm.deleteDescriptionNoNumber|{"docName":"quyết định nhập hàng"}',
    );
    expect(deleteConfirmDescription(translate, undefined, null)).toBe(
      'documentList.confirm.deleteDescriptionNoNumber|{"docName":"chứng từ"}',
    );
  });
});
