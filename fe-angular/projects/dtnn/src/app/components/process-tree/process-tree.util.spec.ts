import type { WfNode } from '@features/document-dynamic/dto/document-dynamic.dto';
import type { DecisionTree } from './dto/process-tree.dto';
import { branchConditionMatches, importFlowOf, progressBadge, treeRoots, visibleBranchBlock } from './process-tree.util';

const node = (init: Partial<WfNode> & Pick<WfNode, 'stepKey' | 'label'>): WfNode =>
  ({ wfStepId: 1, nodeType: 'GROUP', children: [], ...init }) as WfNode;

describe('importFlowOf', () => {
  const steps = [
    node({ stepKey: 'sp_LXK', label: 'Lệnh xuất kho', docType: 'LXK' }),
    node({
      stepKey: 'grp_KTCL',
      label: 'Kiểm tra chất lượng',
      children: [node({ stepKey: 'sp_BBLM', label: 'Biên bản lấy mẫu', docType: 'BBLM' })],
    }),
  ];

  it('nhóm repeatSource=GRID:… là nhánh (chiều nhập)', () => {
    const flow = importFlowOf([
      node({ stepKey: 'grp', label: 'Khu vực', docType: 'QDNH', repeatSource: 'GRID:QDNH.ALLOCATION.BRANCH_UNIT_ID', children: steps }),
    ]);

    expect(flow?.branchDocType).toBe('QDNH');
    expect(flow?.block.map((b) => b.type)).toEqual(['doc', 'qlcl']);
  });

  it('nhóm repeatSource=SELF là nhánh, không cần lưới (Quyết định xuất hàng cấp Chi cục)', () => {
    const flow = importFlowOf([
      node({ stepKey: 'grp', label: 'QĐ xuất hàng', treeLabel: 'Quyết định xuất hàng', docType: 'QDXH', repeatSource: 'self', children: steps }),
    ]);

    expect(flow?.branchDocType).toBe('QDXH');
    expect(flow?.labelByDocType['QDXH']).toBe('Quyết định xuất hàng');
    expect(flow?.block.map((b) => b.type)).toEqual(['doc', 'qlcl']);
  });

  it('BPMN phẳng không có nhóm nhánh ⇒ null (cây báo chưa cấu hình)', () => {
    expect(importFlowOf(steps)).toBeNull();
  });

  it('đọc điều kiện bước hậu kỳ từ BPMN, không giữ danh sách mã chứng từ tại frontend', () => {
    const flow = importFlowOf([node({ stepKey: 'grp', label: 'Nhánh', docType: 'QDNH', repeatSource: 'SELF',
      children: [node({ stepKey: 'custom', label: 'Hậu kỳ', docType: 'CUSTOM', appliesWhen: 'BRANCH_FINISHED=true' })],
    })]);
    expect(flow?.block[0]).toEqual(jasmine.objectContaining({ docTypeCode: 'CUSTOM', afterFinish: true }));
  });

  it('nhóm nhánh thiếu docType ⇒ null', () => {
    expect(importFlowOf([node({ stepKey: 'grp', label: 'x', repeatSource: 'SELF', children: steps })])).toBeNull();
  });

  it('kiểm kê chỉ mở đúng báo cáo và chờ quyết định đã duyệt trước khi hiện khối nhập', () => {
    const flow = importFlowOf([node({ stepKey: 'grp', label: 'Nhánh', docType: 'QDNH', repeatSource: 'SELF',
      finishWhen: "STOCKTAKE_HAS_DIFFERENCE='false' OR STOCKTAKE_RESOLUTION_APPROVED='true'",
      children: [
        node({ stepKey: 'bb', label: 'BB', docType: 'BBKK' }),
        node({ stepKey: 'no', label: 'Không CL', docType: 'BCKK_KCL', treeWhen: "STOCKTAKE_HAS_DIFFERENCE='false'" }),
        node({ stepKey: 'yes', label: 'Có CL', docType: 'BCKK_DXXL', treeWhen: "STOCKTAKE_HAS_DIFFERENCE='true'" }),
        node({ stepKey: 'import', label: 'Nhập', docType: 'PNK', treeWhen: "STOCKTAKE_HAS_DIFFERENCE='true' AND STOCKTAKE_RESOLUTION_APPROVED='true'" }),
      ],
    })])!;
    const codes = (ctx: Record<string, string>) => visibleBranchBlock(flow, ctx).map((item) => item.stepKey);
    expect(codes({})).toEqual(['bb']);
    expect(codes({ STOCKTAKE_HAS_DIFFERENCE: 'false' })).toEqual(['bb', 'no']);
    expect(codes({ STOCKTAKE_HAS_DIFFERENCE: 'true', STOCKTAKE_RESOLUTION_APPROVED: 'false' })).toEqual(['bb', 'yes']);
    expect(codes({ STOCKTAKE_HAS_DIFFERENCE: 'true', STOCKTAKE_RESOLUTION_APPROVED: 'true' })).toEqual(['bb', 'yes', 'import']);
    expect(branchConditionMatches(flow.finishWhen, { STOCKTAKE_HAS_DIFFERENCE: 'true' })).toBeFalse();
    expect(branchConditionMatches(flow.finishWhen, { STOCKTAKE_HAS_DIFFERENCE: 'false' })).toBeTrue();
    expect(branchConditionMatches('bad syntax !!!', {})).toBeFalse();
  });
});

describe('importFlowOf — bước không chuỗi ký (Nhập hàng vào kho)', () => {
  it('subProcess noSignChain (bpm) ⇒ bước mang cờ noSignChain; bước thường không có', () => {
    const flow = importFlowOf([
      node({
        stepKey: 'grp_KHU_VUC',
        label: 'Khu vực',
        docType: 'QDNH',
        repeatSource: 'GRID:QDNH.DETAIL.BRANCH_UNIT_ID',
        children: [
          node({ stepKey: 'sp_PNK', label: 'Phiếu nhập kho', docType: 'PNK' }),
          node({ stepKey: 'sp_NHVK', label: 'Nhập hàng vào kho', docType: 'NHVK', noSignChain: true }),
        ],
      }),
    ]);
    expect(flow?.block.map((b) => (b.type === 'doc' ? [b.docTypeCode, !!b.noSignChain] : null))).toEqual([
      ['PNK', false],
      ['NHVK', true],
    ]);
  });
});

describe('progressBadge — trạng thái serial của Nhập hàng vào kho', () => {
  it('mã đã biết dùng nhãn tiếng Việt của FE (BE dịch theo ngôn ngữ trình duyệt); mã lạ dùng tên BE; chứng từ thường ⇒ null', () => {
    expect(progressBadge({ progressStatus: 'HuyTheoPhieu', progressStatusName: 'Cancelled with receipt' })).toEqual({
      labelKey: '',
      label: 'Hủy theo phiếu',
      tone: 'canceled',
    });
    expect(progressBadge({ progressStatus: 'HoanThanh' })?.label).toBe('Hoàn thành');
    expect(progressBadge({ progressStatus: 'MaLa', progressStatusName: 'Tên lạ' })).toEqual({
      labelKey: '',
      label: 'Tên lạ',
      tone: 'draft',
    });
    expect(progressBadge({ progressStatus: 'MaLa' })).toEqual({ labelKey: '', label: 'MaLa', tone: 'draft' });
    expect(progressBadge({ progressStatus: null })).toBeNull();
    expect(progressBadge({})).toBeNull();
  });
});

describe('treeRoots — gốc ngang cấp khi thay QĐ Cục', () => {
  const qd = (docHeaderId: number) => ({ docHeaderId, docNo: `QD-${docHeaderId}`, docTypeCode: 'QDNH', executionStatus: null, attrs: null });

  it('cuối chuỗi + peerRoots, sắp theo docHeaderId, mỗi gốc giữ nhánh của nó', () => {
    const tree: DecisionTree = {
      chain: [qd(1), qd(30)],
      branches: [],
      peerRoots: [{ node: qd(20), branches: [] }, { node: qd(40), branches: [] }],
    };
    expect(treeRoots(tree).map((r) => r.node?.docHeaderId)).toEqual([20, 30, 40]);
  });

  it('không peer ⇒ 1 gốc; chuỗi rỗng (QĐ tự phát sinh) ⇒ gốc không node; null ⇒ rỗng', () => {
    expect(treeRoots({ chain: [qd(1)], branches: [] }).map((r) => r.node?.docHeaderId)).toEqual([1]);
    expect(treeRoots({ chain: [], branches: [], peerRoots: [] })).toEqual([{ node: null, branches: [] }]);
    expect(treeRoots(null)).toEqual([]);
  });
});
