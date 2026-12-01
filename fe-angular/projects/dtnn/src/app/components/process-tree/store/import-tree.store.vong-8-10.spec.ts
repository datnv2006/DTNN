import { IMPORT_DECISION_FIELD, IMPORT_STOREHOUSE_FIELD } from '../constants/import-tree.const';
import type { DecisionTree, DecisionTreeBranch, ImportFlow, ProcessTreeNode, TreeAction } from '../dto/process-tree.dto';
import { ImportTreeStore } from './import-tree.store';

/**
 * Cây nhập theo BA chốt vòng 8–10 (ra-soat-toan-bo-md-quy-trinh-nhap-hang.md): khoá ô Số QĐ theo mã nhánh (V8 Q3), khoá ⊕
 * theo `lockedDocTypes` (V8 Q9), BC kiểm kê theo từng nhà kho (V8 Q32). Mã chứng từ chỉ là dữ liệu mẫu — store không đọc mã.
 */
const flow: ImportFlow = {
  labelByDocType: { QDNH: 'Quyết định nhập hàng' },
  branchDocType: 'QDNH',
  branchStepKey: 'grp_CHI_CUC',
  branchHeadOptional: true,
  block: [
    { type: 'doc', label: 'Biên bản kiểm kê', stepKey: 'sp_BBKK', docTypeCode: 'BBKK', inspectionKind: null },
    {
      type: 'doc',
      label: 'BC KK không chênh lệch',
      stepKey: 'sp_KCL',
      docTypeCode: 'BCKK_KCL',
      inspectionKind: null,
      treeWhen: "STOCKTAKE_STOREHOUSE_NO_DIFFERENCE='true' OR STOCKTAKE_HAS_DIFFERENCE='false'",
    },
    {
      type: 'doc',
      label: 'BC KK đề xuất xử lý CL',
      stepKey: 'sp_DXXL',
      docTypeCode: 'BCKK_DXXL',
      inspectionKind: null,
      treeWhen: "STOCKTAKE_STOREHOUSE_DIFFERENCE='true' OR STOCKTAKE_HAS_DIFFERENCE='true'",
    },
    {
      type: 'doc',
      label: 'Lệnh nhập kho',
      stepKey: 'sp_LNK',
      docTypeCode: 'LNK',
      inspectionKind: null,
      treeWhen: "STOCKTAKE_HAS_DIFFERENCE='true' AND STOCKTAKE_RESOLUTION_APPROVED='true'",
    },
  ],
};

const baseBranch: DecisionTreeBranch = {
  branchUnitId: 6,
  branchName: 'Chi cục Dự trữ Hà Nội',
  decisions: [],
  docs: [
    { docHeaderId: 31, docNo: 'BBKK-31', docTypeCode: 'BBKK', approvalStatus: 'DaDuyet', storehouseId: '16' },
    { docHeaderId: 32, docNo: 'BBKK-32', docTypeCode: 'BBKK', approvalStatus: 'DaDuyet', storehouseId: '17' },
  ],
  ended: false,
  started: true,
};

const treeOf = (branch: Partial<DecisionTreeBranch>): DecisionTree => ({
  chain: [{ docHeaderId: 11, docNo: 'QD-KK-11', docTypeCode: 'QDNH', executionStatus: 'DangThucHien', attrs: {} }],
  branches: [{ ...baseBranch, ...branch }],
  multiRecordDocTypes: [],
});

const findNode = (nodes: ProcessTreeNode[], pred: (n: ProcessTreeNode) => boolean): ProcessTreeNode | undefined => {
  for (const n of nodes) {
    if (pred(n)) {
      return n;
    }
    const hit = findNode(n.children, pred);
    if (hit) {
      return hit;
    }
  }
  return undefined;
};

const openTarget = (action: TreeAction) => (action.type === 'open' ? action.target : null);

describe('ImportTreeStore — vòng 8–10 (nhập)', () => {
  let store: ImportTreeStore;

  beforeEach(() => {
    store = new ImportTreeStore();
    store.setDirection('import');
    store.init('NHAP_LTM_CLKK_DK');
    store.setFlow(flow);
  });

  it('BC kiểm kê theo từng nhà kho: mỗi nhà kho một dòng đúng loại BC, BC gắn theo storehouseId, ⊕ điền sẵn nhà kho', () => {
    store.applyTree(
      treeOf({
        conditionContext: { STOCKTAKE_STOREHOUSE_DIFFERENCE: 'true', STOCKTAKE_STOREHOUSE_NO_DIFFERENCE: 'true' },
        stocktakeStorehouses: [
          { storehouseId: '16', storehouseName: 'Nhà kho A2', minutesApproved: true, conditionContext: { STOCKTAKE_HAS_DIFFERENCE: 'true' } },
          { storehouseId: '17', storehouseName: 'Nhà kho A3', minutesApproved: true, conditionContext: { STOCKTAKE_HAS_DIFFERENCE: 'false' } },
          { storehouseId: '18', storehouseName: 'Nhà kho A4', minutesApproved: false, conditionContext: {} },
        ],
        docs: [
          ...(baseBranch.docs ?? []),
          { docHeaderId: 41, docNo: 'BCDX-41', docTypeCode: 'BCKK_DXXL', approvalStatus: 'ChoDuyetTP', storehouseId: '16' },
        ],
      }),
    );
    const branch = store.nodes()[1];
    const kcl = branch.children.find((n) => n.label === 'BC KK không chênh lệch') as ProcessTreeNode;
    const dxxl = branch.children.find((n) => n.label === 'BC KK đề xuất xử lý CL') as ProcessTreeNode;

    expect(kcl.children.map((n) => n.label)).toEqual(['Nhà kho A3']);
    expect(dxxl.children.map((n) => n.label)).toEqual(['Nhà kho A2']);
    expect(dxxl.children[0].code).toBe('BCDX-41');
    expect(dxxl.children[0].canAdd).toBeFalse();
    // Bước cần khoá cấp nhánh (QĐ XLCL Đã duyệt) không tách theo nhà kho và chưa hiện
    expect(branch.children.some((n) => n.label === 'Lệnh nhập kho')).toBeFalse();

    const kclRow = kcl.children[0];
    expect(kclRow.canAdd).toBeTrue();
    const target = openTarget(store.add(kclRow.id));
    expect(target?.docTypeCode).toBe('BCKK_KCL');
    expect(target?.prefill[IMPORT_STOREHOUSE_FIELD]).toBe('17');
  });

  it('BC chưa có nhà kho (BE cũ) vẫn hiện dưới bước, chỉ xem', () => {
    store.applyTree(
      treeOf({
        conditionContext: { STOCKTAKE_STOREHOUSE_NO_DIFFERENCE: 'true', STOCKTAKE_STOREHOUSE_DIFFERENCE: 'false' },
        stocktakeStorehouses: [
          { storehouseId: '17', storehouseName: 'Nhà kho A3', minutesApproved: true, conditionContext: { STOCKTAKE_HAS_DIFFERENCE: 'false' } },
        ],
        docs: [{ docHeaderId: 42, docNo: 'BCKCL-42', docTypeCode: 'BCKK_KCL', approvalStatus: 'DaDuyet' }],
      }),
    );
    const kcl = findNode(store.nodes(), (n) => n.label === 'BC KK không chênh lệch') as ProcessTreeNode;
    expect(kcl.children.map((n) => n.code ?? n.label)).toEqual(['Nhà kho A3', 'BCKCL-42']);
  });

  it('BC kiểm kê nhiều bản / nhánh: dòng nhà kho đã có BC còn hiệu lực ẩn ⊕, nhà kho khác vẫn lập được', () => {
    const storehouses = (lockedOf16: string[]) => [
      {
        storehouseId: '16',
        storehouseName: 'Nhà kho A2',
        minutesApproved: true,
        conditionContext: { STOCKTAKE_HAS_DIFFERENCE: 'true' },
        lockedDocTypes: lockedOf16,
      },
      { storehouseId: '19', storehouseName: 'Nhà kho A5', minutesApproved: true, conditionContext: { STOCKTAKE_HAS_DIFFERENCE: 'true' } },
    ];
    const tree = (lockedOf16: string[], status: string): DecisionTree => ({
      ...treeOf({
        conditionContext: { STOCKTAKE_STOREHOUSE_DIFFERENCE: 'true', STOCKTAKE_STOREHOUSE_NO_DIFFERENCE: 'false' },
        stocktakeStorehouses: storehouses(lockedOf16),
        docs: [{ docHeaderId: 41, docNo: 'BCDX-41', docTypeCode: 'BCKK_DXXL', approvalStatus: status, storehouseId: '16' }],
      }),
      multiRecordDocTypes: ['BCKK_KCL', 'BCKK_DXXL'],
    });
    const rows = () =>
      (findNode(store.nodes(), (n) => n.label === 'BC KK đề xuất xử lý CL') as ProcessTreeNode).children;

    store.applyTree(tree(['BCKK_DXXL'], 'DaDuyet'));
    expect(rows().map((n) => [n.label, n.canAdd])).toEqual([
      ['Nhà kho A2', false],
      ['Nhà kho A5', true],
    ]);
    expect(rows()[0].children.map((n) => n.code)).toEqual(['BCDX-41']);

    // Chỉ còn BC Đã hủy ⇒ BE không khoá ⇒ lập lại được, bản cũ vẫn xem được
    store.applyTree(tree([], 'DaHuy'));
    expect(rows().map((n) => n.canAdd)).toEqual([true, true]);
    expect(rows()[0].children.map((n) => n.code)).toEqual(['BCDX-41']);
  });

  it('lockedDocTypes: ⊕ của loại bị khoá ẩn, loại khác giữ nguyên', () => {
    store.applyTree(treeOf({ docs: [], lockedDocTypes: ['BBKK'] }));
    const bbkk = findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode;
    expect(bbkk.canAdd).toBeFalse();

    store.applyTree(treeOf({ docs: [], lockedDocTypes: [] }));
    expect((findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode).canAdd).toBeTrue();
  });

  it('nhánh có mã nhánh BE: Số QĐ điền sẵn và KHOÁ khi lập mới; xem bản đã lưu cũng khoá', () => {
    store.applyTree(
      treeOf({
        branchKey: '11:6',
        docs: [{ docHeaderId: 31, docNo: 'BBKK-31', docTypeCode: 'BBKK', approvalStatus: 'DaDuyet', storehouseId: '16', branchKey: '11:6' }],
      }),
    );
    const bbkk = findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode;
    const view = openTarget(store.activate(bbkk.id));
    expect(view?.mode).toBe('view');
    expect(view?.lockedFields).toContain(IMPORT_DECISION_FIELD.parentDecisionNo);

    store.applyTree(treeOf({ branchKey: '11:6', docs: [] }));
    const fresh = findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode;
    const add = openTarget(store.add(fresh.id));
    expect(add?.prefill[IMPORT_DECISION_FIELD.parentDecisionNo]).toBe('QD-KK-11');
    expect(add?.lockedFields).toContain(IMPORT_DECISION_FIELD.parentDecisionNo);
  });

  it('nhánh chưa có mã nhánh (dữ liệu cũ): Số QĐ điền sẵn nhưng vẫn đổi được như trước', () => {
    store.applyTree(treeOf({ docs: [] }));
    const bbkk = findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode;
    const add = openTarget(store.add(bbkk.id));
    expect(add?.prefill[IMPORT_DECISION_FIELD.parentDecisionNo]).toBe('QD-KK-11');
    expect(add?.lockedFields ?? []).not.toContain(IMPORT_DECISION_FIELD.parentDecisionNo);
  });

  it('mã nhánh BE làm khoá nhánh: Kết thúc của nhánh vẫn đọc đúng trạng thái đã kết thúc', () => {
    store.applyTree(treeOf({ branchKey: '11:6', ended: true, docs: [] }));
    const end = findNode(store.nodes(), (n) => n.kind === 'end') as ProcessTreeNode;
    expect(end.badge).not.toBeNull();
    const bbkk = findNode(store.nodes(), (n) => n.label === 'Biên bản kiểm kê') as ProcessTreeNode;
    expect(bbkk.canAdd).toBeFalse();
  });
});

describe('ImportTreeStore — vòng 8–10 không đổi cây xuất', () => {
  const exportFlow: ImportFlow = {
    labelByDocType: { QDXH: 'Quyết định/Công văn xuất hàng' },
    branchDocType: 'QDXH',
    branchStepKey: 'grp_CHI_CUC',
    branchHeadOptional: false,
    block: [{ type: 'doc', label: 'Lệnh xuất kho', stepKey: 'sp_LXK', docTypeCode: 'LXK', inspectionKind: null }],
  };
  const exportTree: DecisionTree = {
    chain: [{ docHeaderId: 11, docNo: 'QDX-11', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} }],
    branches: [
      {
        branchUnitId: 6,
        branchName: 'Chi cục Dự trữ Hà Nội',
        decisions: [
          { docHeaderId: 21, docNo: 'QDXH/0008', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} },
        ],
        docs: [],
        ended: false,
        branchKey: null,
        lockedDocTypes: [],
        stocktakeStorehouses: [],
      },
    ],
  };

  it('nhánh xuất (BE không trả mã nhánh): Số QĐ lập mới không bị khoá thêm, ⊕ giữ nguyên', () => {
    const store = new ImportTreeStore();
    store.setDirection('export');
    store.init('XUAT_X');
    store.setFlow(exportFlow);
    store.applyTree(exportTree);
    const lxk = findNode(store.nodes(), (n) => n.label === 'Lệnh xuất kho') as ProcessTreeNode;
    expect(lxk.canAdd).toBeTrue();
    const add = openTarget(store.add(lxk.id));
    expect(add?.prefill[IMPORT_DECISION_FIELD.parentDecisionNo]).toBe('QDXH/0008');
    expect(add?.lockedFields).toEqual([]);
  });

  it('cây xuất có cùng dữ liệu trước/sau khi thêm các trường mới của BE (null / rỗng) ⇒ node giống hệt', () => {
    const build = (tree: DecisionTree) => {
      const store = new ImportTreeStore();
      store.setDirection('export');
      store.init('XUAT_X');
      store.setFlow(exportFlow);
      store.applyTree(tree);
      return store.nodes();
    };
    const legacy: DecisionTree = {
      ...exportTree,
      branches: exportTree.branches.map(({ branchKey, lockedDocTypes, stocktakeStorehouses, ...rest }) => rest),
    };
    expect(build(exportTree)).toEqual(build(legacy));
  });
});
