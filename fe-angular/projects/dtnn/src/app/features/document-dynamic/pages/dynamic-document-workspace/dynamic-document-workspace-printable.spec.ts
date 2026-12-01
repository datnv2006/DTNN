import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Nút Xem văn bản theo cờ `printable` của `/render` (E2E 30/10 G-03): loại chứng từ không khai mẫu in và bản ghi không có
 * văn bản lưu ⇒ BE trả `false` ⇒ ẩn nút. FE không khai mã chứng từ nào.
 */
describe('DynamicDocumentWorkspaceComponent — ẩn Xem văn bản khi không có văn bản', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let workspace: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = null;
  });

  it('BE trả printable=false ⇒ ẩn', () => {
    workspace.renderedDoc = { code: 'CT', printable: false };
    expect(workspace.printable()).toBeFalse();
  });

  it('BE trả true, không trả cờ (BE cũ) hoặc chưa dựng form ⇒ hiện', () => {
    workspace.renderedDoc = { code: 'CT', printable: true };
    expect(workspace.printable()).toBeTrue();
    workspace.renderedDoc = { code: 'CT' };
    expect(workspace.printable()).toBeTrue();
    workspace.renderedDoc = null;
    expect(workspace.printable()).toBeTrue();
  });
});
