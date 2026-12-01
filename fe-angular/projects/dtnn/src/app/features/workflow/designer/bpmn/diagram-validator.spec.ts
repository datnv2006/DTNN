import { validateDiagram, validateProcessKey } from './diagram-validator';
import { conditionVarCatalog } from './condition-variables';

// Dựng business object tối giản giống bpmn-moddle: phần tử + mũi tên trỏ sourceRef/targetRef.
const node = (type: string, id: string, name = '', extra: Record<string, unknown> = {}) => ({ $type: `bpmn:${type}`, id, name, ...extra });
const flow = (id: string, from: any, to: any, condition?: string) => ({
  $type: 'bpmn:SequenceFlow',
  id,
  sourceRef: from,
  targetRef: to,
  conditionExpression: condition ? { body: condition } : undefined,
});
const withDocType = (code: string) => ({
  extensionElements: { values: [{ $type: 'flowable:Properties', values: [{ name: 'docType', value: code }] }] },
});
const defs = (flowElements: any[]) => ({ rootElements: [{ $type: 'bpmn:Process', id: 'P', flowElements }] });
const keys = (d: any) => validateDiagram(d).map((i) => i.key.replace('workflow.validate.', ''));

describe('validateProcessKey', () => {
  it('hợp lệ: chữ IN HOA, số, gạch dưới, bắt đầu bằng chữ cái, tối đa 100', () => {
    for (const ok of ['QT_20261006_152339', 'NHAP_LTM_DTHAU', 'A', 'X'.repeat(100)]) {
      expect(validateProcessKey(ok)).withContext(ok).toBeNull();
    }
  });

  it('sai định dạng: chữ thường, dấu chấm/gạch ngang, khoảng trắng, bắt đầu bằng số/gạch dưới, rỗng', () => {
    for (const bad of ['qt_abc', 'Process_1', 'NHAP.LTM', 'NHAP-LTM', 'QT 1', '1QT', '_QT', '']) {
      expect(validateProcessKey(bad)?.key).withContext(bad).toBe('workflow.validate.processKeyFormat');
    }
  });

  it('quá 100 ký tự', () => {
    expect(validateProcessKey('X'.repeat(101))?.key).toBe('workflow.validate.processKeyTooLong');
  });
});

describe('validateDiagram', () => {
  /** Mẫu chuẩn: bắt đầu → ký → rẽ nhánh → Đã duyệt / Từ chối. */
  function approvalFlow(okCond = '${approved == true}', noCond = '${approved == false}') {
    const s = node('StartEvent', 's', 'Gửi duyệt');
    const t = node('UserTask', 't', 'Thủ kho ký');
    const g = node('ExclusiveGateway', 'g', 'Ký?');
    const ok = node('EndEvent', 'ok', 'Đã duyệt');
    const no = node('EndEvent', 'no', 'Từ chối');
    return [s, t, g, ok, no, flow('f1', s, t), flow('f2', t, g), flow('f3', g, ok, okCond), flow('f4', g, no, noCond)];
  }

  it('sơ đồ đúng mẫu: không lỗi', () => {
    expect(keys(defs(approvalFlow()))).toEqual([]);
  });

  it('rẽ nhánh chỉ 1 đường ra', () => {
    const s = node('StartEvent', 's');
    const g = node('ExclusiveGateway', 'g', 'Ký?');
    const e = node('EndEvent', 'e');
    expect(keys(defs([s, g, e, flow('f1', s, g), flow('f2', g, e, '${approved == true}')]))).toEqual(['gatewayOneBranch']);
  });

  it('rẽ nhánh GỘP (nhiều vào, 1 ra) là hợp lệ', () => {
    const s = node('StartEvent', 's');
    const a = node('UserTask', 'a');
    const b = node('UserTask', 'b');
    const split = node('ParallelGateway', 'split');
    const join = node('ExclusiveGateway', 'join');
    const e = node('EndEvent', 'e');
    const els = [s, a, b, split, join, e, flow('f0', s, split), flow('f1', split, a), flow('f2', split, b),
      flow('f3', a, join), flow('f4', b, join), flow('f5', join, e)];
    expect(keys(defs(els))).toEqual([]);
  });

  it('1 nhánh để trống điều kiện là hợp lệ (quy ước của quy trình mẫu: nhánh đi tiếp để trống)', () => {
    expect(keys(defs(approvalFlow('', '${approved == false}')))).toEqual([]);
  });

  it('2 nhánh cùng để trống điều kiện: lỗi; đặt 1 nhánh làm mặc định thì hết lỗi', () => {
    const els = approvalFlow('', '');
    expect(keys(defs(els))).toEqual(['manyNoCondition']);

    const g = els.find((e: any) => e.id === 'g') as any;
    g.default = els.find((e: any) => e.id === 'f4');
    expect(keys(defs(els))).toEqual([]);
  });

  it('điều kiện gõ sai tên biến (tester 08/10): ${ypeCode == ...}, ${proved == true} ⇒ lỗi, nêu đúng tên biến', () => {
    const issues = validateDiagram(defs(approvalFlow("${ypeCode == 'QDNH'}", '${proved == false}')));
    expect(issues.map((i) => i.key)).toEqual(['workflow.validate.conditionUnknownVar', 'workflow.validate.conditionUnknownVar']);
    expect(issues.map((i) => i.params['name'])).toEqual(['ypeCode', 'proved']);
  });

  it('danh mục AP_DOMAIN đã nạp thì dùng danh mục đó thay bản dự phòng (admin thêm biến không cần sửa code)', () => {
    try {
      conditionVarCatalog.set(['approved', 'soLanNhap']);
      expect(keys(defs(approvalFlow('${soLanNhap > 1}', '${approved == false}')))).toEqual([]);
      const issues = validateDiagram(defs(approvalFlow("${docTypeCode == 'QDNH'}", '${approved == false}')));
      expect(issues.map((i) => i.params['name'])).toEqual(['docTypeCode']);
      expect(issues[0].params['allowed']).toBe('approved, soLanNhap');
    } finally {
      conditionVarCatalog.set([]);
    }
  });

  it('biến hệ thống có truyền, từ khoá EL, execution.getVariable, chuỗi trong nháy: không báo', () => {
    for (const ok of [
      "${docTypeCode == 'QDNH' && inspectionKind == 'TRUOC'}",
      '${approved == true and not empty rejectReason}',
      "${execution.getVariable('inspectionKind') == null}",
      "${direction eq 'IMPORT' || docNo != null}",
      "${docTypeCode == 'proved ypeCode'}",
    ]) {
      expect(keys(defs(approvalFlow(ok, '${approved == false}')))).withContext(ok).toEqual([]);
    }
  });

  it('điều kiện sai cú pháp: ===, = đơn, thiếu ${ }', () => {
    for (const bad of ["${docTypeCode === 'QDNH'}", "${docTypeCode = 'QDNH'}", "docTypeCode == 'QDNH'", '${approved !== false}']) {
      const issues = validateDiagram(defs(approvalFlow(bad, '${approved == false}')));
      expect(issues.map((i) => i.key)).withContext(bad).toEqual(['workflow.validate.conditionSyntax']);
      expect(issues[0].params).withContext(bad).toEqual(jasmine.objectContaining({ target: 'Đã duyệt', condition: bad }));
    }
  });

  it('điều kiện đúng cú pháp không bị báo: ==, !=, >=, dấu = nằm trong chuỗi', () => {
    for (const ok of ["${docTypeCode == 'QDNH'}", '${approved != false}', '${orgUnitId >= 3}', "${docNo == 'a=b'}"]) {
      expect(keys(defs(approvalFlow(ok, '${approved == false}')))).withContext(ok).toEqual([]);
    }
  });

  it('2 nhánh trùng điều kiện (khác khoảng trắng vẫn tính là trùng)', () => {
    const issues = validateDiagram(defs(approvalFlow('${approved == true}', '${approved==true}')));
    expect(issues.map((i) => i.key)).toEqual(['workflow.validate.duplicateCondition']);
    expect(issues[0].params).toEqual(jasmine.objectContaining({ a: 'Đã duyệt', b: 'Từ chối' }));
  });

  it('tên quy trình hoặc tên phần tử quá 255 ký tự', () => {
    const els = approvalFlow();
    (els.find((e: any) => e.id === 't') as any).name = 'B'.repeat(256);
    const d: any = defs(els);
    d.rootElements[0].name = 'Q'.repeat(300);
    const issues = validateDiagram(d);
    expect(issues.map((i) => i.key)).toEqual(['workflow.validate.nameTooLong', 'workflow.validate.nameTooLong']);
    expect(issues[0].params).toEqual(jasmine.objectContaining({ length: '300', max: '255' }));

    d.rootElements[0].name = 'Q'.repeat(255);
    (els.find((e: any) => e.id === 't') as any).name = 'B'.repeat(255);
    expect(keys(d)).toEqual([]);
  });

  it('phần tử không nối: bước, điểm bắt đầu, điểm kết thúc', () => {
    const els = [node('StartEvent', 's1'), node('UserTask', 't1', 'Lơ lửng'), node('EndEvent', 'e1')];
    expect(keys(defs(els))).toEqual(['startNoOutgoing', 'notConnected', 'endNoIncoming']);
  });

  describe('loại chứng từ của nhóm', () => {
    function routedGroup(groupExtra: Record<string, unknown>) {
      const s = node('StartEvent', 's');
      const g = node('ExclusiveGateway', 'g', 'Loại chứng từ?');
      const inner = [node('StartEvent', 'is'), node('EndEvent', 'ie')];
      inner.push(flow('if', inner[0], inner[1]) as any);
      const sp1 = node('SubProcess', 'sp1', 'Quyết định xuất hàng', { ...groupExtra, flowElements: inner });
      const sp2 = node('SubProcess', 'sp2', 'Báo cáo', { ...withDocType('BCKQ'), flowElements: [] });
      const e = node('EndEvent', 'e');
      return [s, g, sp1, sp2, e, flow('f0', s, g), flow('f1', g, sp1, "${docTypeCode == 'QDXH'}"),
        flow('f2', g, sp2, "${docTypeCode == 'BCKQ'}"), flow('f3', sp1, e), flow('f4', sp2, e)];
    }

    it('khớp mã: không lỗi (và kiểm cả phần tử bên trong nhóm)', () => {
      expect(keys(defs(routedGroup(withDocType('QDXH'))))).toEqual([]);
    });

    it('khác mã docTypeCode của mũi tên vào', () => {
      const issues = validateDiagram(defs(routedGroup(withDocType('BCKQ'))));
      expect(issues.map((i) => i.key)).toEqual(['workflow.validate.groupDocTypeMismatch']);
      expect(issues[0].params).toEqual(jasmine.objectContaining({ docType: 'BCKQ', code: 'QDXH' }));
    });

    it('nhóm chưa chọn loại chứng từ', () => {
      expect(keys(defs(routedGroup({})))).toEqual(['groupNoDocType']);
    });
  });
});
