import { TestBed } from '@angular/core/testing';
import {
  EXPORT_DECISION_GROUP_ID,
  EXPORT_DECISION_NEW_ID,
  EXPORT_OPEN_LABEL,
  IMPORT_START_LABEL,
} from '../constants/import-tree.const';
import type {
  DecisionTree,
  DecisionTreeDoc,
  ImportFlow,
  ProcessTreeDirection,
  ProcessTreeNode,
} from '../dto/process-tree.dto';
import { ImportTreeStore } from './import-tree.store';

const flow: ImportFlow = {
  labelByDocType: { QDXH: 'Quyết định/Công văn xuất hàng', QDNH: 'Quyết định nhập hàng' },
  branchDocType: 'QDXH',
  branchStepKey: 'grp_CHI_CUC',
  branchHeadOptional: false,
  block: [{ type: 'doc', label: 'Lệnh xuất kho', stepKey: 'sp_LXK', docTypeCode: 'LXK', inspectionKind: null }],
};

const tree: DecisionTree = {
  chain: [
    { docHeaderId: 11, docNo: 'MOCK-13', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: { ISSUING_ORG_NAME: 'Cục Dự trữ Nhà nước' } },
  ],
  branches: [
    {
      branchUnitId: 6,
      branchName: 'Chi cục Dự trữ Hà Nội',
      decisions: [
        { docHeaderId: 21, docNo: 'QDXH/0008', docTypeCode: 'QDXH', executionStatus: 'ChuaThucHien', attrs: { ISSUING_ORG_NAME: 'Chi cục Dự trữ Hà Nội' } },
      ],
      docs: [],
      ended: false,
    },
  ],
};

describe('ImportTreeStore — cây xuất có node nhóm Quyết định/Công văn xuất hàng', () => {
  let store: ImportTreeStore;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [ImportTreeStore] });
    store = TestBed.inject(ImportTreeStore);
    store.setFlow(flow);
  });

  it('màn lập mới QĐ xuất (chưa có cây): node nhóm + node QĐ chưa mã được chọn', () => {
    store.setDirection('export');
    const [group] = store.nodes();
    expect(group.id).toBe(EXPORT_DECISION_GROUP_ID);
    expect(group.canAdd).toBeFalse(); // QĐ xuất không tạo trong cây (md §4.3)
    expect(group.children.map((c) => c.id)).toEqual([EXPORT_DECISION_NEW_ID]);
    expect(store.selectedId()).toBe(EXPORT_DECISION_NEW_ID);
  });

  it('đã có cây: chuỗi + nhánh nằm dưới node nhóm, nhãn QĐ/CV + Đơn vị ban hành, chọn sẵn QĐ đang mở', () => {
    store.setDirection('export');
    store.focus(21);
    store.applyTree(tree);
    const [group] = store.nodes();
    expect(store.nodes()).toHaveSize(1);
    expect(group.children.map((c) => c.label)).toEqual(['QĐ/CV Cục Dự trữ Nhà nước', 'QĐ/CV Chi cục Dự trữ Hà Nội']);
    expect(group.children.every((c) => c.level === 1)).toBeTrue();
    expect(group.children[1].children[0].level).toBe(2);
    expect(store.selectedId()).toBe(group.children[1].id);
  });

  it('node nhóm không có "+": bấm thêm không mở form lập QĐ, không sinh node QĐ chưa mã', () => {
    store.setDirection('export');
    store.applyTree(tree);
    const [group] = store.nodes();
    expect(group.canAdd).toBeFalse();
    expect(group.addTarget).toBeNull();
    const action = store.add(EXPORT_DECISION_GROUP_ID);
    expect(action.type).toBe('none');
    expect(store.nodes()[0].children.some((c) => c.id === EXPORT_DECISION_NEW_ID)).toBeFalse();
  });

  it('các node "+" khác của cây xuất vẫn còn (nhóm Lệnh xuất kho của QĐ Chi cục)', () => {
    store.setDirection('export');
    store.applyTree(tree);
    const branch = store.nodes()[0].children[1];
    expect(branch.children.some((c) => c.canAdd)).toBeTrue();
  });

  it('chiều nhập giữ nguyên: chuỗi và nhánh ở cấp gốc, không có node nhóm', () => {
    store.setDirection('import');
    expect(store.nodes()).toHaveSize(0);
    store.applyTree(tree);
    expect(store.nodes().map((n) => n.level)).toEqual([0, 0]);
    expect(store.nodes().some((n) => n.id === EXPORT_DECISION_GROUP_ID)).toBeFalse();
    expect(store.nodes()[1].label).toBe('Chi cục Dự trữ Hà Nội');
    expect(store.selectedId()).toBeNull();
  });
});

describe('ImportTreeStore — "+" Hiển thị bộ hồ sơ đi kèm ở QĐ xuất cấp Chi cục', () => {
  const notStarted: DecisionTree = { ...tree, branches: [{ ...tree.branches[0], started: false }] };
  let store: ImportTreeStore;

  beforeEach(() => {
    store = new ImportTreeStore();
    store.init(null);
    store.setFlow(flow);
  });

  it('xuất chưa mở: chỉ node QĐ (mở xem được), "+" mở bộ hồ sơ trên chính QĐ Chi cục', () => {
    store.setDirection('export');
    store.applyTree(notStarted);
    const branch = store.nodes()[0].children[1];
    expect(branch.label).toBe('QĐ/CV Chi cục Dự trữ Hà Nội');
    expect(branch.children).toHaveSize(0);
    expect(branch.navigable).toBeTrue();
    expect(branch.canAdd).toBeTrue();
    expect(branch.addTarget).toBe(EXPORT_OPEN_LABEL);
    expect(store.add(branch.id)).toEqual({ type: 'start', nodeId: branch.id, branchLabel: 'Chi cục Dự trữ Hà Nội' });
    expect(store.startTarget(branch.id)).toEqual({ anchorId: 21, branchUnitId: null });
  });

  it('xuất đã mở (BE không gửi started = false): nhánh hiện bộ chứng từ như cũ, không có nút mở', () => {
    store.setDirection('export');
    store.applyTree(tree);
    const branch = store.nodes()[0].children[1];
    expect(branch.children.length).toBeGreaterThan(0);
    expect(branch.addTarget).not.toBe(EXPORT_OPEN_LABEL);
    expect(store.startTarget(branch.id)).toBeNull();
  });

  // X1 30/10: BE luôn gửi cờ branchOpening — QĐ Chi cục xuất phải mang true (BE suy theo cấu hình cấp), không thì không có
  // QĐ đầu nhánh ⇒ "+" mở form lập QĐ mới, "+" chứng từ báo thiếu QĐ, Kết thúc không có đích
  const flagged = (opening: boolean): DecisionTree => ({
    ...tree,
    branches: [{ ...tree.branches[0], decisions: [{ ...tree.branches[0].decisions[0], branchOpening: opening }] }],
  });

  it('BE gửi branchOpening=true ở QĐ Chi cục: nhánh chưa mở ⇒ "+" là Bắt đầu (popup), không lập QĐ mới', () => {
    store.setDirection('export');
    const t = flagged(true);
    store.applyTree({ ...t, branches: [{ ...t.branches[0], started: false }] });
    const branch = store.nodes()[0].children[1];
    expect(branch.code).toBe('QDXH/0008');
    expect(branch.addTarget).toBe(EXPORT_OPEN_LABEL);
    expect(store.add(branch.id)).toEqual({ type: 'start', nodeId: branch.id, branchLabel: 'Chi cục Dự trữ Hà Nội' });
  });

  it('BE gửi branchOpening=true: nhánh đã mở ⇒ "+" chứng từ điền sẵn Số QĐ của nhánh, Kết thúc có đích', () => {
    store.setDirection('export');
    store.applyTree(flagged(true));
    const branch = store.nodes()[0].children[1];
    const step = branch.children.find((n) => n.label === 'Lệnh xuất kho');
    expect(step).toBeDefined();
    const action = store.add(step!.id);
    expect(action.type).toBe('open');
    expect(action.type === 'open' ? action.target.prefill : null).toEqual(jasmine.objectContaining({ DECISION_NO: 'QDXH/0008' }));
    expect(store.endTarget(branch.id)).toEqual({ id: 21, branchUnitId: null });
  });

  it('BE gửi branchOpening=false ở mọi QĐ (lỗi X1 trước 30/10): không có QĐ đầu nhánh ⇒ "+" chứng từ báo thiếu QĐ', () => {
    store.setDirection('export');
    store.applyTree(flagged(false));
    const branch = store.nodes()[0].children[1];
    const step = branch.children.find((n) => n.label === 'Lệnh xuất kho');
    expect(store.add(step!.id).type).toBe('needGiaoNv');
  });

  it('nhập giữ nguyên: Bắt đầu theo QĐ sinh nhánh + Chi cục trong lưới', () => {
    store.setDirection('import');
    store.applyTree(notStarted);
    const branch = store.nodes()[1];
    expect(branch.addTarget).toBe(IMPORT_START_LABEL);
    expect(store.startTarget(branch.id)).toEqual({ anchorId: 11, branchUnitId: 6 });
  });
});

const END_NODE_ID = 'chi-cuc-1-ket-thuc';

const FLOW: ImportFlow = {
  labelByDocType: { QDXH: 'Quyết định xuất hàng' },
  branchDocType: 'QDXH',
  branchStepKey: 'grp_CHI_CUC',
  branchHeadOptional: false,
  block: [
    { type: 'doc', label: 'Phiếu xuất kho', stepKey: 'sp_PXK', docTypeCode: 'PXK', inspectionKind: null },
    { type: 'doc', label: 'Báo cáo kết quả', stepKey: 'sp_BCKQ', docTypeCode: 'BCKQ', inspectionKind: null },
  ],
};

const doc = (id: number, docTypeCode: string, approvalStatus: string, finishExempt = false): DecisionTreeDoc => ({
  docHeaderId: id,
  docNo: `${docTypeCode}-${id}`,
  docTypeCode,
  approvalStatus,
  finishExempt,
});

const treeWith = (docs: DecisionTreeDoc[]): DecisionTree => ({
  chain: [{ docHeaderId: 1, docNo: 'QD-CUC', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} }],
  branches: [
    {
      branchUnitId: 6,
      branchName: 'Chi cục A',
      decisions: [{ docHeaderId: 2, docNo: 'QD-CC', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} }],
      docs,
      ended: false,
    },
  ],
});

describe('ImportTreeStore — node Kết thúc', () => {
  const storeOf = (direction: ProcessTreeDirection, docs: DecisionTreeDoc[]): ImportTreeStore => {
    const store = new ImportTreeStore();
    store.setDirection(direction);
    store.init(null);
    store.setFlow(FLOW);
    store.applyTree(treeWith(docs));
    return store;
  };

  it('xuất: còn chứng từ Chờ duyệt thì không cho kết thúc và liệt kê số chứng từ', () => {
    const store = storeOf('export', [doc(10, 'PXK', 'ChoDuyet'), doc(11, 'PXK', 'DaDuyet')]);

    expect(store.activate(END_NODE_ID)).toEqual(
      jasmine.objectContaining({ type: 'end', allowed: false, pending: ['PXK-10'] }),
    );
  });

  it('xuất: chứng từ BE gắn cờ miễn trừ (Báo cáo kết quả) đang Chờ duyệt không chặn kết thúc', () => {
    const store = storeOf('export', [doc(10, 'PXK', 'DaDuyet'), doc(12, 'BCKQ', 'ChoDuyet', true)]);

    expect(store.activate(END_NODE_ID)).toEqual(jasmine.objectContaining({ type: 'end', allowed: true, pending: [] }));
  });

  it('xuất: không có cờ miễn trừ thì chứng từ Chờ duyệt nào cũng chặn, kể cả Báo cáo kết quả', () => {
    const store = storeOf('export', [doc(12, 'BCKQ', 'ChoDuyet')]);

    expect(store.activate(END_NODE_ID)).toEqual(
      jasmine.objectContaining({ type: 'end', allowed: false, pending: ['BCKQ-12'] }),
    );
  });

  it('xuất: mã trạng thái nhiều cấp (ChoDuyetKTV) cũng là Chờ duyệt', () => {
    const store = storeOf('export', [doc(10, 'PXK', 'ChoDuyetKTV')]);

    expect(store.activate(END_NODE_ID)).toEqual(
      jasmine.objectContaining({ type: 'end', allowed: false, pending: ['PXK-10'] }),
    );
  });

  it('xuất: chứng từ Dự thảo / Từ chối không chặn kết thúc', () => {
    const store = storeOf('export', [doc(10, 'PXK', 'DuThao'), doc(11, 'PXK', 'TuChoi')]);

    expect(store.activate(END_NODE_ID)).toEqual(jasmine.objectContaining({ type: 'end', allowed: true, pending: [] }));
  });

  it('nhập: còn chứng từ Chờ duyệt cũng chặn kết thúc (chốt 19/10, BE chặn cùng luật)', () => {
    const store = storeOf('import', [doc(10, 'PXK', 'ChoDuyet')]);

    expect(store.activate(END_NODE_ID)).toEqual(
      jasmine.objectContaining({ type: 'end', allowed: false, pending: ['PXK-10'] }),
    );
  });

  it('xuất: nhánh đã kết thúc thì bấm node Kết thúc để Mở lại hồ sơ (BR8)', () => {
    const store = storeOf('export', [doc(10, 'PXK', 'DaDuyet')]);
    const ended = treeWith([doc(10, 'PXK', 'DaDuyet')]);
    ended.branches[0].ended = true;
    store.applyTree(ended);

    expect(store.activate(END_NODE_ID)).toEqual(jasmine.objectContaining({ type: 'reopen', nodeId: END_NODE_ID }));
  });

  it('nhập: nhánh đã kết thúc thì bấm node Kết thúc không làm gì (không có luồng Mở lại)', () => {
    const store = storeOf('import', [doc(10, 'PXK', 'DaDuyet')]);
    const ended = treeWith([doc(10, 'PXK', 'DaDuyet')]);
    ended.branches[0].ended = true;
    store.applyTree(ended);

    expect(store.activate(END_NODE_ID).type).toBe('none');
  });

  describe('nhánh xuất quá hạn thực hiện (md §6.4, BR9)', () => {
    const overdueStore = (direction: ProcessTreeDirection) => {
      const store = storeOf(direction, [doc(10, 'PXK', 'DaDuyet')]);
      const tree = treeWith([doc(10, 'PXK', 'DaDuyet')]);
      Object.assign(tree.branches[0], { overdue: true, overdueDays: 3, deadline: '2026-10-09' });
      store.applyTree(tree);
      return store;
    };
    const find = (nodes: ProcessTreeNode[], id: string): ProcessTreeNode | undefined => {
      for (const node of nodes) {
        const hit = node.id === id ? node : find(node.children, id);
        if (hit) {
          return hit;
        }
      }
      return undefined;
    };
    const branch = (store: ImportTreeStore) => find(store.nodes(), 'chi-cuc-1')!;

    it('node QĐ gắn nhãn Quá hạn, toàn nhánh mất ⊕', () => {
      const store = overdueStore('export');

      expect(branch(store).badge?.labelKey).toBe('processTree.overdue.badge');
      expect(branch(store).children.every((node) => !node.canAdd)).toBeTrue();
    });

    it('bấm node Kết thúc không làm gì (BE chặn Kết thúc khi quá hạn)', () => {
      expect(overdueStore('export').activate(END_NODE_ID).type).toBe('none');
    });

    it('thông báo đỏ nêu số ngày quá hạn và hạn dd/mm/yyyy', () => {
      expect(overdueStore('export').overdueNoticeOf('chi-cuc-1')).toEqual(
        jasmine.objectContaining({ days: 3, deadline: '09/10/2026' }),
      );
    });

    it('nhánh đã Kết thúc không tính quá hạn', () => {
      const store = overdueStore('export');
      const tree = treeWith([doc(10, 'PXK', 'DaDuyet')]);
      Object.assign(tree.branches[0], { overdue: true, ended: true, overdueDays: 3, deadline: '2026-10-09' });
      store.applyTree(tree);

      expect(store.overdueNoticeOf('chi-cuc-1')).toBeNull();
    });

    it('chiều nhập không áp quá hạn', () => {
      expect(overdueStore('import').overdueNoticeOf('chi-cuc-1')).toBeNull();
    });
  });

  it('bước khai sau Kết thúc đứng cuối, chỉ mở lập khi nhánh đã kết thúc', () => {
    const store = storeOf('import', [doc(10, 'PXK', 'DaDuyet')]);
    store.setFlow({ ...FLOW, block: FLOW.block.map((item) => item.stepKey === 'sp_BCKQ' ? { ...item, afterFinish: true } : item) });
    const branch = () => store.nodes().find((node) => node.id === 'chi-cuc-1')!;
    expect(branch().children.map((node) => node.stepKey)).toEqual(['sp_PXK', 'ket-thuc-nhap-hang', 'sp_BCKQ']);
    expect(branch().children.map((node) => node.circleText)).toEqual(['1', '2', '3']);
    expect(branch().children[2].canAdd).toBeFalse();
    expect(store.add('chi-cuc-1-sp_BCKQ').type).toBe('none');

    const ended = treeWith([doc(10, 'PXK', 'DaDuyet')]); ended.branches[0].ended = true;
    store.applyTree(ended);
    expect(branch().children[0].canAdd).toBeFalse();
    expect(branch().children[2].canAdd).toBeTrue();
    expect(store.add('chi-cuc-1-sp_BCKQ')).toEqual(jasmine.objectContaining({
      type: 'open', target: jasmine.objectContaining({ docTypeCode: 'BCKQ', locked: false }),
    }));
  });
});

describe('ImportTreeStore — biên bản QLCL lập từ cây: Số HĐ + Số QĐ theo nhánh và khoá', () => {
  const QLCL_FLOW: ImportFlow = {
    labelByDocType: { QDGNV: 'Quyết định giao nhiệm vụ' },
    branchDocType: 'QDGNV',
    branchStepKey: 'grp_CHI_CUC',
    branchHeadOptional: false,
    block: [
      { type: 'doc', label: 'Phiếu kiểm tra chất lượng', stepKey: 'sp_PKTCL', docTypeCode: 'PKTCL', inspectionKind: null },
      { type: 'doc', label: 'Phiếu nhập kho', stepKey: 'sp_PNK', docTypeCode: 'PNK', inspectionKind: null },
    ],
  };
  const DECISION_NO = 'DECISION_NO';
  const CONTRACT_NO = 'CONTRACT_NO';

  const head = (attrs: Record<string, string>, docHeaderId = 2, expired = false) => ({
    docHeaderId,
    docNo: `QD-CC-${docHeaderId}`,
    docTypeCode: 'QDGNV',
    executionStatus: 'DangThucHien',
    attrs,
    expired,
  });
  const treeOf = (decisions: ReturnType<typeof head>[], docs: DecisionTreeDoc[] = []): DecisionTree => ({
    chain: [{ docHeaderId: 1, docNo: 'QD-CUC', docTypeCode: 'QDNH', executionStatus: 'DangThucHien', attrs: {} }],
    multiRecordDocTypes: [], // mỗi loại một bản / nhánh ⇒ bản ghi hiện ngay trên node bước
    branches: [{ branchUnitId: 6, branchName: 'Chi cục A', decisions, docs, ended: false }],
  });
  const storeOf = (decisions: ReturnType<typeof head>[], docs: DecisionTreeDoc[] = []): ImportTreeStore => {
    const store = new ImportTreeStore();
    store.setDirection('import');
    store.init(null);
    store.setFlow(QLCL_FLOW);
    store.setDocTypes([
      { code: 'PKTCL', name: 'Phiếu kiểm tra chất lượng', docGroup: 'QUALITY' } as never,
      { code: 'PNK', name: 'Phiếu nhập kho', docGroup: 'NHAP_HANG' } as never,
    ]);
    store.applyTree(treeOf(decisions, docs));
    return store;
  };
  const targetOfAdd = (store: ImportTreeStore, stepKey: string) => {
    const action = store.add(`chi-cuc-1-${stepKey}`);
    if (action.type !== 'open') {
      throw new Error(`mong đợi open, nhận ${action.type}`);
    }
    return action.target;
  };

  it('thêm mới QLCL: điền Số QĐ + Số HĐ của nhánh và khoá cả hai', () => {
    const target = targetOfAdd(storeOf([head({ CONTRACT_NO: 'HD-01' })]), 'sp_PKTCL');

    expect(target.prefill).toEqual({ [DECISION_NO]: 'QD-CC-2', [CONTRACT_NO]: 'HD-01' });
    expect(target.lockedFields).toEqual([DECISION_NO, CONTRACT_NO]);
  });

  it('thêm mới QLCL: Số HĐ lấy từ chứng từ của nhánh (Lệnh nhập kho) khi QĐ không khai hợp đồng', () => {
    const lnk = (id: number, contractNo: string | null): DecisionTreeDoc => ({
      docHeaderId: id, docNo: `LNK-${id}`, docTypeCode: 'LNK', approvalStatus: 'DaDuyet', contractNo,
    });
    const one = targetOfAdd(storeOf([head({})], [lnk(20, ' HD-LNK '), lnk(21, null)]), 'sp_PKTCL');
    expect(one.prefill[CONTRACT_NO]).toBe('HD-LNK');
    expect(one.lockedFields).toContain(CONTRACT_NO);

    const two = targetOfAdd(storeOf([head({})], [lnk(20, 'HD-1'), lnk(21, 'HD-2')]), 'sp_PKTCL');
    expect(two.prefill[CONTRACT_NO]).toBeUndefined();
    expect(two.lockedFields).not.toContain(CONTRACT_NO);
  });

  it('thêm mới QLCL: nhánh không có hợp đồng thì để trống, chỉ khoá Số QĐ — không đoán số', () => {
    const target = targetOfAdd(storeOf([head({})]), 'sp_PKTCL');

    expect(target.prefill).toEqual({ [DECISION_NO]: 'QD-CC-2' });
    expect(target.lockedFields).toEqual([DECISION_NO]);
  });

  it('thêm mới QLCL: nhánh có nhiều hợp đồng khác nhau thì không chọn hộ, bỏ QĐ hết hiệu lực', () => {
    const many = targetOfAdd(storeOf([head({ CONTRACT_NO: 'HD-01' }), head({ CONTRACT_NO: 'HD-02' }, 3)]), 'sp_PKTCL');
    expect(many.prefill[CONTRACT_NO]).toBeUndefined();
    expect(many.lockedFields).not.toContain(CONTRACT_NO);

    const withExpired = targetOfAdd(
      storeOf([head({ CONTRACT_NO: 'HD-OLD' }, 3, true), head({ CONTRACT_NO: 'HD-01' }, 2)]),
      'sp_PKTCL',
    );
    expect(withExpired.prefill[CONTRACT_NO]).toBe('HD-01');
  });

  it('chứng từ không thuộc QLCL: Số QĐ điền sẵn nhưng vẫn đổi được, không điền / không khoá Số HĐ', () => {
    const target = targetOfAdd(storeOf([head({ CONTRACT_NO: 'HD-01' })]), 'sp_PNK');

    expect(target.prefill).toEqual({ [DECISION_NO]: 'QD-CC-2' });
    expect(target.lockedFields).toEqual([]);
  });

  it('xem biên bản QLCL đã lưu: không điền sẵn (giữ số đã lưu), khoá Số QĐ + Số HĐ', () => {
    const store = storeOf([head({ CONTRACT_NO: 'HD-01' })], [doc(10, 'PKTCL', 'DuThao')]);
    const action = store.activate('chi-cuc-1-sp_PKTCL');

    expect(action.type).toBe('open');
    if (action.type === 'open') {
      expect(action.target.mode).toBe('view');
      expect(action.target.prefill).toEqual({});
      expect(action.target.lockedFields).toEqual([DECISION_NO, CONTRACT_NO]);
    }
  });

  it('xem chứng từ không thuộc QLCL: không khoá gì', () => {
    const store = storeOf([head({})], [doc(11, 'PNK', 'DuThao')]);
    const action = store.activate('chi-cuc-1-sp_PNK');

    expect(action.type).toBe('open');
    if (action.type === 'open') {
      expect(action.target.lockedFields).toEqual([]);
    }
  });

  it('Bước tiếp theo mở form của bước kế trong cùng nhánh và điền Số QĐ, không tạo bản ghi', () => {
    const store = storeOf([head({})], [doc(10, 'PKTCL', 'DaDuyet')]);
    expect(store.nextStep(10)).toEqual(jasmine.objectContaining({ type: 'open', target: jasmine.objectContaining({
      docTypeCode: 'PNK', mode: 'add', prefill: { DECISION_NO: 'QD-CC-2' },
    }) }));
    expect(store.nextStep(999).type).toBe('none');
  });

  it('Bước tiếp theo mở bản ghi sẵn có thay vì lập trùng, bước cuối không đi sang nhánh khác', () => {
    const store = storeOf([head({})], [doc(10, 'PKTCL', 'DaDuyet'), doc(11, 'PNK', 'DuThao')]);
    expect(store.nextStep(10)).toEqual(jasmine.objectContaining({ type: 'open', target: jasmine.objectContaining({
      docTypeCode: 'PNK', mode: 'view', recordId: '11',
    }) }));
    expect(store.nextStep(11).type).toBe('none');
  });
});

describe('ImportTreeStore — KTCL trước khi xuất kho: Số quyết định của nhánh vào đúng ô của từng biên bản', () => {
  const step = (docTypeCode: string) => ({
    type: 'doc' as const,
    label: docTypeCode,
    stepKey: `sp_${docTypeCode}`,
    docTypeCode,
    inspectionKind: '4',
  });
  const KTCL_FLOW: ImportFlow = {
    labelByDocType: { QDGNV: 'Quyết định giao nhiệm vụ' },
    branchDocType: 'QDGNV',
    branchStepKey: 'grp_CHI_CUC',
    branchHeadOptional: false,
    block: [...['BBLM', 'PKNCL', 'BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH'].map(step), { ...step('LXK'), inspectionKind: null }],
  };
  const storeOf = (docs: DecisionTreeDoc[] = []): ImportTreeStore => {
    const store = new ImportTreeStore();
    store.setDirection('import');
    store.init(null);
    store.setFlow(KTCL_FLOW);
    store.setDocTypes(
      ['BBLM', 'PKNCL', 'BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']
        .map((code) => ({ code, name: code, docGroup: 'QUALITY' }) as never)
        .concat([{ code: 'LXK', name: 'Lệnh xuất kho', docGroup: 'XUAT_HANG' } as never]),
    );
    store.applyTree({
      chain: [{ docHeaderId: 1, docNo: 'QD-CUC', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} }],
      multiRecordDocTypes: [],
      branches: [
        {
          branchUnitId: 6,
          branchName: 'Chi cục A',
          decisions: [{ docHeaderId: 2, docNo: 'QDX-CC-2', docTypeCode: 'QDGNV', executionStatus: 'DangThucHien', attrs: {} }],
          docs,
          ended: false,
        },
      ],
    });
    return store;
  };
  const addTarget = (store: ImportTreeStore, docTypeCode: string) => {
    const action = store.add(`chi-cuc-1-sp_${docTypeCode}`);
    if (action.type !== 'open') {
      throw new Error(`mong đợi open, nhận ${action.type}`);
    }
    return action.target;
  };

  it('biên bản Vật tư (BBLM_VT, BBBGM_VT): điền + khoá ORDER_NO, không điền DECISION_NO', () => {
    for (const code of ['BBLM_VT', 'BBBGM_VT']) {
      const target = addTarget(storeOf(), code);

      expect(target.prefill).withContext(code).toEqual({ ORDER_NO: 'QDX-CC-2', INSPECTION_KIND: '4' });
      expect(target.lockedFields).withContext(code).toEqual(['INSPECTION_KIND', 'ORDER_NO']);
    }
  });

  // BBKTNQ: cấu hình 28/10 mang số QĐ ở DECISION_NO (DOC_TYPE_FIELD 4942) — điền vào ORDER_NO là mất số QĐ nhánh (G2 29/10)
  it('Lương thực · Muối (BBLM, PKNCL) và BBKTNQ: điền + khoá DECISION_NO', () => {
    for (const code of ['BBLM', 'PKNCL', 'BBKTNQ']) {
      const target = addTarget(storeOf(), code);

      expect(target.prefill).withContext(code).toEqual({ DECISION_NO: 'QDX-CC-2', INSPECTION_KIND: '4' });
      expect(target.lockedFields).withContext(code).toEqual(['INSPECTION_KIND', 'DECISION_NO']);
    }
  });

  it('xem biên bản Vật tư đã lưu: khoá ORDER_NO (ô số quyết định thật) chứ không khoá DECISION_NO', () => {
    const store = storeOf([{ ...doc(30, 'BBBGM_VT', 'DuThao'), inspectionKind: '4' }]);
    const action = store.activate('chi-cuc-1-sp_BBBGM_VT');

    expect(action.type).toBe('open');
    if (action.type === 'open') {
      expect(action.target.prefill).toEqual({});
      expect(action.target.lockedFields).toEqual(['ORDER_NO', 'CONTRACT_NO']);
    }
  });

  it('chứng từ không thuộc QLCL (Lệnh xuất kho) không đổi: điền DECISION_NO, không khoá Số QĐ', () => {
    const target = addTarget(storeOf(), 'LXK');

    expect(target.prefill).toEqual({ DECISION_NO: 'QDX-CC-2' });
    expect(target.lockedFields).toEqual([]);
  });
});

describe('ImportTreeStore — cây xuất chỉ bung đúng nhánh đang mở (md xuất hàng §4.3)', () => {
  const lxkFlow: ImportFlow = {
    labelByDocType: { QDXH: 'Quyết định xuất hàng' },
    branchDocType: 'QDXH',
    branchStepKey: 'grp_CHI_CUC',
    branchHeadOptional: false,
    block: [
      { type: 'doc', label: 'Lệnh xuất kho', stepKey: 'sp_LXK', docTypeCode: 'LXK', inspectionKind: null },
      { type: 'doc', label: 'Phiếu xuất kho', stepKey: 'sp_PXK', docTypeCode: 'PXK', inspectionKind: null },
    ],
  };
  const branch = (unitId: number, decisionId: number, docs: DecisionTreeDoc[]) => ({
    branchUnitId: unitId,
    branchName: `Chi cục ${unitId}`,
    decisions: [
      { docHeaderId: decisionId, docNo: `QDX-${decisionId}`, docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} },
    ],
    docs,
    ended: false,
  });
  const twoBranches: DecisionTree = {
    chain: [{ docHeaderId: 1, docNo: 'QD-CUC', docTypeCode: 'QDXH', executionStatus: 'DangThucHien', attrs: {} }],
    multiRecordDocTypes: ['LXK'],
    branches: [
      branch(6, 2, [doc(10, 'LXK', 'DaDuyet'), doc(11, 'LXK', 'DuThao'), doc(12, 'PXK', 'DuThao')]),
      branch(7, 3, [doc(20, 'LXK', 'DaDuyet')]),
    ],
  };

  const storeOf = (direction: ProcessTreeDirection): ImportTreeStore => {
    const store = new ImportTreeStore();
    store.setDirection(direction);
    store.init('XUAT_LTM_XBAN');
    store.setFlow(lxkFlow);
    store.applyTree(twoBranches);
    return store;
  };
  /** id → collapsed của mọi node có con. */
  const collapsedMap = (store: ImportTreeStore): Record<string, boolean> => {
    const out: Record<string, boolean> = {};
    const walk = (nodes: ReturnType<ImportTreeStore['nodes']>) => {
      for (const n of nodes) {
        if (n.children.length) {
          out[n.id] = !!n.collapsed;
        }
        walk(n.children);
      }
    };
    walk(store.nodes());
    return out;
  };
  const findByRecord = (store: ImportTreeStore, recordCode: string) => {
    let hit: ReturnType<ImportTreeStore['nodes']>[number] | null = null;
    const walk = (nodes: ReturnType<ImportTreeStore['nodes']>) => {
      for (const n of nodes) {
        if (n.code === recordCode) {
          hit = n;
        }
        walk(n.children);
      }
    };
    walk(store.nodes());
    if (!hit) {
      throw new Error(`không thấy node ${recordCode}`);
    }
    return hit as ReturnType<ImportTreeStore['nodes']>[number];
  };
  const branchIds = (store: ImportTreeStore) => store.nodes()[0].children.slice(1).map((n) => n.id);

  beforeEach(() => sessionStorage.clear());

  it('chưa chọn gì: chỉ nhóm QĐ gốc mở, mọi nhánh / nhóm bước khác thu gọn', () => {
    const store = storeOf('export');
    const state = collapsedMap(store);

    expect(state[EXPORT_DECISION_GROUP_ID]).toBeFalse();
    expect(Object.entries(state).filter(([id]) => id !== EXPORT_DECISION_GROUP_ID).every(([, c]) => c)).toBeTrue();
  });

  it('chọn một Lệnh xuất kho: bung đúng đường tới nó; nhánh QĐ khác và nhóm bước khác vẫn thu', () => {
    const store = storeOf('export');
    const [branchA, branchB] = branchIds(store);

    store.activate(findByRecord(store, 'LXK-10').id);
    const state = collapsedMap(store);

    expect(state[branchA]).toBeFalse();
    expect(state[branchB]).toBeTrue();
    const lxkGroupA = Object.keys(state).find((id) => id.startsWith(branchA) && id.endsWith('sp_LXK'));
    expect(lxkGroupA && state[lxkGroupA]).toBeFalse();
    const otherGroups = Object.keys(state).filter((id) => id.startsWith(branchA) && id !== lxkGroupA && id !== branchA);
    expect(otherGroups.every((id) => state[id])).toBeTrue();
  });

  it('chọn sang nhánh khác: nhánh cũ tự thu lại', () => {
    const store = storeOf('export');
    const [branchA, branchB] = branchIds(store);

    store.activate(findByRecord(store, 'LXK-10').id);
    store.activate(findByRecord(store, 'LXK-20').id);
    const state = collapsedMap(store);

    expect(state[branchA]).toBeTrue();
    expect(state[branchB]).toBeFalse();
  });

  it('mở một chứng từ của nhánh từ danh sách bên ngoài: chọn sẵn node của nó và bung đường tới đó', () => {
    const store = storeOf('export');
    const [branchA, branchB] = branchIds(store);
    store.toggle(branchB); // trạng thái thu/mở cũ trong phiên bị bỏ khi mở bản ghi khác

    store.focus(10);
    const state = collapsedMap(store);

    expect(store.selectedId()).toBe(findByRecord(store, 'LXK-10').id);
    expect(state[branchA]).toBeFalse();
    expect(state[branchB]).toBeTrue();
  });

  it('nút tròn vẫn thu / mở tay được; mở sẵn nhánh vừa mở bộ hồ sơ vẫn chạy', () => {
    const store = storeOf('export');
    const [branchA, branchB] = branchIds(store);

    store.toggle(branchB);
    expect(collapsedMap(store)[branchB]).toBeFalse();
    store.toggle(branchB);
    expect(collapsedMap(store)[branchB]).toBeTrue();

    store.expand(branchA);
    expect(collapsedMap(store)[branchA]).toBeFalse();
  });

  it('cây nhập: mặc định chỉ bung cấp 1, nhóm bước bên trong thu gọn', () => {
    const store = storeOf('import');
    const state = collapsedMap(store);
    const levelOne = store.nodes().filter((n) => n.children.length).map((n) => n.id);

    expect(levelOne.length).toBeGreaterThan(0);
    expect(levelOne.every((id) => state[id] === false)).toBeTrue();
    expect(Object.entries(state).filter(([id]) => !levelOne.includes(id)).every(([, c]) => c)).toBeTrue();
  });

  it('cây nhập: xem một phiếu thì bung đúng nhánh phiếu đó, nhóm bước khác vẫn thu', () => {
    const store = storeOf('import');
    const before = collapsedMap(store);
    const target = findByRecord(store, 'LXK-10');

    store.activate(target.id);
    const state = collapsedMap(store);

    const stillCollapsed = Object.keys(before).filter((id) => before[id]);
    expect(stillCollapsed.some((id) => !state[id])).toBeTrue(); // nhóm chứa phiếu vừa bung
    expect(stillCollapsed.some((id) => state[id])).toBeTrue(); // nhóm khác vẫn thu
  });
});
