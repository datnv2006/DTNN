import type { DecisionTree, DecisionTreeBranch, ImportFlow, ProcessTreeNode } from '../dto/process-tree.dto';
import { ImportTreeStore } from './import-tree.store';

/** Cây nhập theo md 0-thiet-ke-tong-quan.md §4.3, §4.3.2 + contract BE Phase E (peerRoots, readOnly, progressStatus). */
const FLOW: ImportFlow = {
  labelByDocType: { QDNH: 'Quyết định nhập hàng' },
  branchDocType: 'QDNH',
  branchStepKey: 'grp_KHU_VUC',
  branchHeadOptional: false,
  block: [
    { type: 'doc', label: 'Phiếu nhập kho', stepKey: 'sp_PNK', docTypeCode: 'PNK', inspectionKind: null },
    {
      type: 'doc',
      label: 'Nhập hàng vào kho',
      stepKey: 'sp_NHVK',
      docTypeCode: 'NHVK',
      inspectionKind: null,
      noSignChain: true,
    },
  ],
};

const qd = (docHeaderId: number, docNo: string, extra: Record<string, unknown> = {}) => ({
  docHeaderId,
  docNo,
  docTypeCode: 'QDNH',
  executionStatus: 'DangThucHien',
  attrs: {},
  ...extra,
});

const branch = (unit: number, name: string, extra: Partial<DecisionTreeBranch> = {}): DecisionTreeBranch => ({
  branchUnitId: unit,
  branchName: name,
  decisions: [],
  docs: [],
  ended: false,
  ...extra,
});

function storeWith(tree: DecisionTree): ImportTreeStore {
  const store = new ImportTreeStore();
  store.init('NHAP_VT_DTHAU');
  store.setDirection('import');
  store.setFlow(FLOW);
  store.applyTree({ multiRecordDocTypes: [], ...tree });
  return store;
}

const byLabel = (nodes: ProcessTreeNode[], label: string): ProcessTreeNode[] => nodes.filter((n) => n.label === label);

describe('ImportTreeStore — thay QĐ Cục: QĐ cũ và QĐ thay thế là gốc ngang cấp (§4.3.2, BA chốt vòng 6–7)', () => {
  const tree: DecisionTree = {
    chain: [qd(5, 'QD-BTC'), qd(30, 'QD-CUC-MOI')],
    branches: [
      branch(6, 'Chi cục A', {
        started: false,
        readOnly: true,
        continuedOnDocHeaderId: 20,
        continuedOnDocNo: 'QD-CUC-CU',
        startBlockedReason: 'Chi cục A tiếp tục nhập trên nhánh QĐ QD-CUC-CU.',
      }),
      branch(7, 'Chi cục B', { started: false }),
    ],
    peerRoots: [
      {
        node: qd(20, 'QD-CUC-CU'),
        branches: [
          branch(6, 'Chi cục A', {
            decisions: [qd(40, 'QD-GNV-A', { branchOpening: true })],
            docs: [{ docHeaderId: 41, docNo: 'PNK-41', docTypeCode: 'PNK', approvalStatus: 'DaDuyet' }],
          }),
        ],
      },
    ],
  };

  it('chuỗi cấp trên, rồi từng gốc theo docHeaderId kèm nhánh của nó', () => {
    const store = storeWith(tree);
    expect(store.nodes().map((n) => n.code ?? n.label)).toEqual([
      'QD-BTC',
      'QD-CUC-CU',
      'QD-GNV-A',
      'QD-CUC-MOI',
      'Chi cục A',
      'Chi cục B',
    ]);
    expect(store.nodes().every((n) => n.level === 0)).toBeTrue();
    // Gốc nào cũng mở được QĐ của nó
    expect(store.nodes()[1].navigable).toBeTrue();
    expect(store.nodes()[3].navigable).toBeTrue();
  });

  it('Chi cục có ở cả QĐ cũ: dưới QĐ mới chỉ đọc — không ⊕, bấm báo đang nhập trên QĐ cũ', () => {
    const store = storeWith(tree);
    const [, readOnly] = byLabel(store.nodes(), 'Chi cục A');
    expect(readOnly.canAdd).toBeFalse();
    expect(readOnly.inactive).toBeTrue();
    expect(readOnly.children).toHaveSize(0);
    expect(readOnly.badge?.label).toBe('Nhập trên QĐ QD-CUC-CU');
    expect(store.add(readOnly.id).type).toBe('none');
    expect(store.startTarget(readOnly.id)).toBeNull();
    expect(store.activate(readOnly.id)).toEqual({
      type: 'startBlocked',
      message: 'Chi cục A tiếp tục nhập trên nhánh QĐ QD-CUC-CU.',
    });
  });

  it('Chi cục chỉ có ở QĐ mới: ⊕ Bắt đầu theo QĐ mới; nhánh dưới QĐ cũ Kết thúc theo QĐ của nhánh đó', () => {
    const store = storeWith(tree);
    const ccB = byLabel(store.nodes(), 'Chi cục B')[0];
    expect(store.startTarget(ccB.id)).toEqual({ anchorId: 30, branchUnitId: 7 });

    const startedA = store.nodes().find((n) => n.code === 'QD-GNV-A');
    const end = startedA?.children.find((c) => c.kind === 'end');
    expect(end).toBeDefined();
    expect(store.endTarget(end?.id ?? '')).toEqual({ id: 40, branchUnitId: null });
    store.confirmEnd(end?.id ?? '');
    const after = store.nodes().find((n) => n.code === 'QD-GNV-A');
    expect(after?.children.find((c) => c.kind === 'end')?.badge).not.toBeNull();
  });

  it('khoá nhánh theo gốc: cùng Chi cục dưới 2 QĐ Cục là 2 nhánh riêng (Kết thúc không lây)', () => {
    const both: DecisionTree = {
      ...tree,
      branches: [branch(6, 'Chi cục A', { decisions: [qd(50, 'QD-GNV-A2', { branchOpening: true })] })],
    };
    const store = storeWith(both);
    const oldEnd = store.nodes().find((n) => n.code === 'QD-GNV-A')?.children.find((c) => c.kind === 'end');
    store.confirmEnd(oldEnd?.id ?? '');
    const newEnd = store.nodes().find((n) => n.code === 'QD-GNV-A2')?.children.find((c) => c.kind === 'end');
    expect(newEnd?.badge).toBeNull();
    expect(store.endTarget(newEnd?.id ?? '')).toEqual({ id: 50, branchUnitId: null });
  });

  it('không có peerRoots: dựng như trước (gốc là cuối chuỗi, id node giữ nguyên)', () => {
    const store = storeWith({ chain: tree.chain, branches: [branch(7, 'Chi cục B', { started: false })] });
    expect(store.nodes().map((n) => n.id)).toEqual(['qd-chain-1', 'qd-chain-2', 'chi-cuc-1']);
    expect(store.startTarget('chi-cuc-1')).toEqual({ anchorId: 30, branchUnitId: 7 });
  });
});

describe('ImportTreeStore — ⊕ Bắt đầu cho QĐ Chi cục tự phát sinh đứng gốc (QĐ ĐCNB Chi cục, QĐ kiểm kê)', () => {
  const selfTree = (branchUnitId: number | null): DecisionTree => ({
    chain: [],
    branches: [
      branch(branchUnitId ?? 0, 'Chi cục Dự trữ Hà Nội', {
        branchUnitId,
        started: false,
        decisions: [qd(822, 'KK/QĐ-CCHN', { branchOpening: true, executionStatus: 'ChuaThucHien' })],
      }),
    ],
  });

  it('node Chi cục mang số QĐ, bấm mở QĐ; "+" là Bắt đầu, gọi BE bằng id chính QĐ đó', () => {
    const store = storeWith(selfTree(6));
    const [node] = store.nodes();
    expect(node.code).toBe('KK/QĐ-CCHN');
    expect(node.navigable).toBeTrue();
    expect(node.canAdd).toBeTrue();
    expect(store.add(node.id)).toEqual({ type: 'start', nodeId: node.id, branchLabel: 'Chi cục Dự trữ Hà Nội' });
    expect(store.startTarget(node.id)).toEqual({ anchorId: 822, branchUnitId: 6 });
    const open = store.activate(node.id);
    expect(open.type === 'open' && open.target.recordId).toBe('822');
  });

  it('BE không suy được Chi cục: vẫn Bắt đầu được trên chính QĐ (branchUnitId rỗng)', () => {
    const store = storeWith(selfTree(null));
    expect(store.startTarget(store.nodes()[0].id)).toEqual({ anchorId: 822, branchUnitId: null });
  });

  it('BE chặn (QĐ chưa Đã duyệt) ⇒ báo ngay thông báo BE, không popup', () => {
    const tree = selfTree(6);
    tree.branches[0].startBlockedReason = 'QĐ chưa được duyệt.';
    const store = storeWith(tree);
    expect(store.add(store.nodes()[0].id)).toEqual({ type: 'startBlocked', message: 'QĐ chưa được duyệt.' });
  });
});

describe('ImportTreeStore — ⊕ theo đích BE startDocHeaderId (nhánh từ QĐ Cục / QĐ tự phát sinh có hoặc không căn cứ)', () => {
  const ccNode = (store: ImportTreeStore, docNo: string): ProcessTreeNode => {
    const node = store.nodes().find((n) => n.code === docNo);
    if (!node) {
      throw new Error(`không thấy node ${docNo}`);
    }
    return node;
  };

  it('nhánh từ bảng phân bổ QĐ Cục: gọi bằng QĐ sinh nhánh (cả gốc ngang cấp) + Chi cục', () => {
    const store = storeWith({
      chain: [qd(30, 'QD-CUC-MOI')],
      branches: [branch(7, 'Chi cục B', { started: false, startDocHeaderId: 30 })],
      peerRoots: [{ node: qd(20, 'QD-CUC-CU'), branches: [branch(8, 'Chi cục C', { started: false, startDocHeaderId: 20 })] }],
    });
    expect(store.startTarget(byLabel(store.nodes(), 'Chi cục B')[0].id)).toEqual({ anchorId: 30, branchUnitId: 7 });
    expect(store.startTarget(byLabel(store.nodes(), 'Chi cục C')[0].id)).toEqual({ anchorId: 20, branchUnitId: 8 });
  });

  it('nhánh từ QĐ Cục mà thiếu Chi cục: không gọi BE (BE cần Chi cục để ghi trên QĐ Cục)', () => {
    const store = storeWith({
      chain: [qd(30, 'QD-CUC')],
      branches: [branch(0, 'QD-LA', { branchUnitId: null, started: false, startDocHeaderId: 30 })],
    });
    expect(store.startTarget(byLabel(store.nodes(), 'QD-LA')[0].id)).toBeNull();
  });

  it('QĐ tự phát sinh không căn cứ: gọi bằng chính QĐ đó', () => {
    const store = storeWith({
      chain: [],
      branches: [
        branch(6, 'Chi cục Dự trữ Hà Nội', {
          started: false,
          startDocHeaderId: 822,
          decisions: [qd(822, 'KK/QĐ-CCHN', { branchOpening: true, executionStatus: 'ChuaThucHien' })],
        }),
      ],
    });
    expect(store.startTarget(ccNode(store, 'KK/QĐ-CCHN').id)).toEqual({ anchorId: 822, branchUnitId: 6 });
  });

  describe('QĐ kiểm kê đột xuất căn cứ "QĐ kiểm kê từ Cục" (QĐ Cục ở chuỗi, nhánh vẫn mở bằng QĐ Chi cục — §4.3.2)', () => {
    const basedOnCuc = (startDocHeaderId: number | undefined, branchUnitId: number | null = 6): DecisionTree => ({
      chain: [qd(1440, 'KK/QĐ-CUC', { attrs: { DECISION_KIND: 'QĐ kiểm kê từ Cục' } })],
      branches: [
        branch(branchUnitId ?? 0, 'Chi cục Dự trữ Hà Nội', {
          branchUnitId,
          started: false,
          startDocHeaderId,
          decisions: [qd(1447, 'KK-DX/QĐ-CCHN', { branchOpening: true, executionStatus: 'ChuaThucHien' })],
        }),
      ],
    });

    it('gọi bằng QĐ Chi cục, KHÔNG bằng QĐ Cục cuối chuỗi', () => {
      const store = storeWith(basedOnCuc(1447));
      const node = ccNode(store, 'KK-DX/QĐ-CCHN');
      expect(store.add(node.id).type).toBe('start');
      expect(store.startTarget(node.id)).toEqual({ anchorId: 1447, branchUnitId: 6 });
    });

    it('BE không suy được Chi cục: vẫn gọi bằng QĐ Chi cục (BE tự lấy Chi cục của QĐ)', () => {
      const store = storeWith(basedOnCuc(1447, null));
      expect(store.startTarget(ccNode(store, 'KK-DX/QĐ-CCHN').id)).toEqual({ anchorId: 1447, branchUnitId: null });
    });

    it('BE cũ (không có startDocHeaderId): giữ cách suy cũ theo gốc cây', () => {
      const store = storeWith(basedOnCuc(undefined));
      expect(store.startTarget(ccNode(store, 'KK-DX/QĐ-CCHN').id)).toEqual({ anchorId: 1440, branchUnitId: 6 });
    });
  });
});

describe('ImportTreeStore — node Nhập hàng vào kho theo serial, không vòng đời văn bản (md §4.3)', () => {
  const treeWith = (progressStatus: string | null, progressStatusName: string | null = null): DecisionTree => ({
    chain: [qd(1, 'QD-CUC')],
    branches: [
      branch(6, 'Chi cục A', {
        decisions: [qd(2, 'QD-GNV', { branchOpening: true })],
        docs: [
          { docHeaderId: 3, docNo: 'PNK-3', docTypeCode: 'PNK', approvalStatus: 'DaDuyet' },
          {
            docHeaderId: 4,
            docNo: 'NHVK-4',
            docTypeCode: 'NHVK',
            approvalStatus: 'DuThao',
            voucherNo: 'PNK-3',
            progressStatus,
            progressStatusName,
          },
        ],
      }),
    ],
  });
  const nhvkOf = (store: ImportTreeStore): ProcessTreeNode | undefined =>
    store.nodes()[1].children.find((c) => c.label === 'Nhập hàng vào kho');

  it('Đang nhập / Hoàn thành theo progressStatus BE, không hiện Dự thảo', () => {
    const doing = nhvkOf(storeWith(treeWith('DangNhap', 'Đang nhập')));
    expect(doing?.code).toBe('NHVK-4');
    expect(doing?.badge).toEqual({ labelKey: '', label: 'Đang nhập', tone: 'pending' });

    const done = nhvkOf(storeWith(treeWith('HoanThanh')));
    expect(done?.badge).toEqual({ labelKey: '', label: 'Hoàn thành', tone: 'approved' });
    expect(done?.circle).toBe('completed');

    expect(nhvkOf(storeWith(treeWith('HuyTheoPhieu')))?.badge?.label).toBe('Hủy theo phiếu');
  });

  it('chứng từ thường giữ vòng đời văn bản', () => {
    const pnk = storeWith(treeWith('DangNhap')).nodes()[1].children.find((c) => c.label === 'Phiếu nhập kho');
    expect(pnk?.badge?.labelKey).toBe('processTree.status.daDuyet');
  });

  it('mở node NHVK: đích mang noSignChain (màn chi tiết không Gửi duyệt); PNK thì không', () => {
    const store = storeWith(treeWith('DangNhap'));
    const action = store.activate(nhvkOf(store)?.id ?? '');
    expect(action.type === 'open' && action.target.noSignChain).toBeTrue();
    const pnk = store.nodes()[1].children.find((c) => c.label === 'Phiếu nhập kho');
    const pnkAction = store.activate(pnk?.id ?? '');
    expect(pnkAction.type === 'open' && pnkAction.target.noSignChain).toBeFalsy();
  });

  it('lập NHVK mới từ cây: lưu xong chưa có trạng thái serial thì không gắn "Dự thảo"', () => {
    const tree = treeWith(null);
    tree.branches[0].docs = tree.branches[0].docs?.filter((d) => d.docTypeCode !== 'NHVK');
    const store = storeWith(tree);
    const node = nhvkOf(store);
    expect(node?.canAdd).toBeTrue();
    store.add(node?.id ?? '');
    store.saved({ DOC_NO: 'NHVK-9' }, '9');
    expect(nhvkOf(store)?.code).toBe('NHVK-9');
    expect(nhvkOf(store)?.badge).toBeNull();
  });
});
