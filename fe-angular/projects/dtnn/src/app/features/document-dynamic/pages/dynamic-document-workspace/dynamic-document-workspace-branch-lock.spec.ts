import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Mở chứng từ từ danh sách (không qua cây): `/render` trả `branchLockedFields` ⇒ khoá các ô đó như khi mở từ cây (BA chốt
 * vòng 8 Q3, phase H). Ô khoá là dữ liệu BE — FE không khai tên trường. Đường thứ hai: câu MSG_KEY nguyên văn nhận `{1}`… của
 * luật COMPARE.
 */
describe('DynamicDocumentWorkspaceComponent — khoá Số QĐ theo mã nhánh khi mở từ danh sách', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let workspace: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.treeLockedKeys = new Set(['INSPECTION_KIND']);
  });

  it('BE trả trường khoá ⇒ thêm vào ô khoá, giữ ô cây đã khoá', () => {
    workspace.lockBranchFieldsOfRecord({ branchLockedFields: ['DECISION_NO'] }, false);
    expect([...workspace.treeLockedKeys]).toEqual(['INSPECTION_KIND', 'DECISION_NO']);
  });

  it('không có trường khoá (chứng từ xuất / chưa có mã nhánh) hoặc đang nhân bản ⇒ không khoá thêm', () => {
    workspace.lockBranchFieldsOfRecord({ branchLockedFields: [] }, false);
    workspace.lockBranchFieldsOfRecord({}, false);
    workspace.lockBranchFieldsOfRecord({ branchLockedFields: ['DECISION_NO'] }, true);
    expect([...workspace.treeLockedKeys]).toEqual(['INSPECTION_KIND']);
  });

  it('câu MSG_KEY nguyên văn thay {0} bằng tên ô và {1}… bằng tham số luật', () => {
    expect(workspace.translateRuleMessage('{0} ({1}) vượt {2} ({3}).', 'Tích lượng sử dụng', ['90', 'Còn lại', '80'])).toBe(
      'Tích lượng sử dụng (90) vượt Còn lại (80).',
    );
  });
});
