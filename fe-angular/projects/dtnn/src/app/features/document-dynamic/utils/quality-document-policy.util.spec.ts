import { accessTokenUsername, cleanNumberInput, enteredQualityCriterion, qualityBlankGrid, qualityHandoverRefApplies, qualityKind, qualityLocationComplete, qualityLocationError, qualityVtContractDetail, qualityVtContractSuggestions, qualityVtFirstSignerMismatch, qualityVtNoSignerMessage, qualityVtSignedMessage, qualityVtSignLabel, qualityVtSignProgress, qualityVtSignSteps, sensoryQualityCell, summarizeQuality } from './quality-document-policy.util';

describe('Configured quality forms', () => {
  it('only enables the policy explicitly configured on a document', () => {
    expect(qualityKind({ rules: [] })).toBeNull();
    expect(qualityKind({ rules: [{ fieldKey: 'DOC_NO', ruleKind: 'QUALITY_POLICY', ruleParam: '{"kind":"LAB"}' }] })).toBe('LAB');
    expect(qualityKind({ rules: [{ fieldKey: 'DOC_NO', ruleKind: 'QUALITY_POLICY', ruleParam: '{"kind":"LAB"}', status: 0 }] })).toBeNull();
  });
  it('does not count empty placeholder rows as entered criteria', () => {
    expect(enteredQualityCriterion({ UOM: 'kg' })).toBeFalse();
    expect(summarizeQuality({ CRITERIA_SENSORY: [{}], CRITERIA_TECH: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_RESULT: '1' }] }, 'CONTRACT'))
      .toEqual({ total: 1, done: 1, passed: 0, failed: 1, result: '1' });
  });
  it('does not report passing before any assessment', () => {
    expect(summarizeQuality({ CRITERIA: [{ QUALITY_CRITERIA_ID: '1' }] }, 'STANDARD').result).toBe('');
  });
  it('uses sensory buttons only for the matching standard criterion', () => {
    expect(sensoryQualityCell('LAB', 'CRITERIA', 'CRITERIA_VALUE', { CRITERIA_GROUP: 'Chỉ tiêu cảm quan' })).toBeTrue();
    expect(sensoryQualityCell('LAB', 'CRITERIA', 'CRITERIA_VALUE', { TEST_METHOD: 'Theo QCVN' })).toBeFalse();
    expect(sensoryQualityCell(null, 'CRITERIA', 'CRITERIA_VALUE', { TEST_METHOD: 'Cảm quan' })).toBeFalse();
  });
  it('keeps initial manual rows without imposing a minimum on the two groups', () => {
    expect(qualityBlankGrid('LAB', 'CRITERIA_TECH')).toBeTrue();
    expect(qualityBlankGrid('LAB', 'DOSSIER_DOC')).toBeFalse();
    expect(qualityBlankGrid('HANDOVER', 'RECEIVER_REPS')).toBeTrue();
  });
  it('PKTCL (md 02 dòng 81): 2 khung chỉ tiêu Hợp đồng có sẵn 1 dòng trống dù không có QUALITY_POLICY', () => {
    expect(qualityBlankGrid(null, 'CRITERIA_SENSORY', 'PKTCL')).toBeTrue();
    expect(qualityBlankGrid(null, 'CRITERIA_TECH', ' pktcl ')).toBeTrue();
    expect(qualityBlankGrid(null, 'CRITERIA', 'PKTCL')).toBeFalse();
    expect(qualityBlankGrid(null, 'DOSSIER_DOC', 'PKTCL')).toBeFalse();
    expect(qualityBlankGrid(null, 'CRITERIA_TECH', 'BBLM')).toBeFalse();
    expect(qualityBlankGrid(null, 'CRITERIA_TECH')).toBeFalse();
  });
  it('requires the storage location down to the lot, compartment optional', () => {
    expect(qualityLocationComplete({ WAREHOUSE_ID: '1', STOREHOUSE_ID: '2', COMPARTMENT_ID: '3' })).toBeFalse();
    expect(qualityLocationComplete({ WAREHOUSE_ID: '1', STOREHOUSE_ID: '2', COMPARTMENT_ID: '3', LOT_ID: '4' })).toBeTrue();
    expect(qualityLocationComplete({ WAREHOUSE_ID: '1', STOREHOUSE_ID: '2', LOT_ID: '4' })).toBeTrue();
  });
  it('number inputs keep digits only; weight keeps at most 2 decimals', () => {
    expect(cleanNumberInput('3abc')).toBe('3');
    expect(cleanNumberInput('3âsccasc')).toBe('3');
    expect(cleanNumberInput('1,1231231', 2)).toBe('1,12');
    expect(cleanNumberInput('1.5.7', 2)).toBe('1.57');
    expect(cleanNumberInput('12', 2)).toBe('12');
  });
  it('names the first missing storage level', () => {
    expect(qualityLocationError({})).toBe('Vui lòng chọn Điểm kho.');
    expect(qualityLocationError({ WAREHOUSE_ID: '9' })).toBe('Vui lòng chọn Kho.');
    expect(qualityLocationError({ WAREHOUSE_ID: '9', STOREHOUSE_ID: '16' })).toBe('Vui lòng chọn Lô kho.');
    expect(qualityLocationError({ WAREHOUSE_ID: '9', STOREHOUSE_ID: '16', LOT_ID: '21' })).toBeNull();
  });
});

import { QUALITY_STANDARD_HINT, qualityStandardHintApplies } from './quality-document-policy.util';

describe('qualityStandardHintApplies — gợi ý của Phiếu kiểm tra chất lượng khi Quy chuẩn chưa có bảng', () => {
  const standard = { CRITERIA_BASIS: 'STANDARD' };

  it('PKTCL + Quy chuẩn + bảng chỉ tiêu trống ⇒ hiện gợi ý đúng chữ md', () => {
    expect(qualityStandardHintApplies('PKTCL', standard, [])).toBeTrue();
    expect(qualityStandardHintApplies('pktcl', standard, undefined)).toBeTrue();
    expect(QUALITY_STANDARD_HINT).toBe(
      'Chọn Số hợp đồng (Trước khi nhập kho) hoặc đủ Điểm kho, Kho, Ngăn, Lô để tự tải bảng chỉ tiêu theo Tên hàng.',
    );
  });

  it('đã nạp được bảng, hoặc chỉ số theo Hợp đồng ⇒ không hiện', () => {
    expect(qualityStandardHintApplies('PKTCL', standard, [{ CRITERIA_GROUP: 'x' }])).toBeFalse();
    expect(qualityStandardHintApplies('PKTCL', { CRITERIA_BASIS: 'CONTRACT' }, [])).toBeFalse();
    expect(qualityStandardHintApplies('PKTCL', {}, [])).toBeFalse();
  });

  it('chứng từ khác (PKNCL, BBLM…) hoặc không có mã ⇒ không hiện', () => {
    expect(qualityStandardHintApplies('PKNCL', standard, [])).toBeFalse();
    expect(qualityStandardHintApplies('BBLM', standard, [])).toBeFalse();
    expect(qualityStandardHintApplies(null, standard, [])).toBeFalse();
  });
});

describe('thanh tổng hợp chỉ tiêu của Phiếu kiểm tra chất lượng', () => {
  it('đếm theo Quy chuẩn: tổng, đạt, không đạt (kết quả 0 = Đạt, 1 = Không đạt)', () => {
    const rows = { CRITERIA: [{ CRITERIA_RESULT: '0' }, { CRITERIA_RESULT: '0' }, { CRITERIA_RESULT: '1' }, { CRITERIA_RESULT: '' }] };
    expect(summarizeQuality(rows, 'STANDARD')).toEqual(jasmine.objectContaining({ total: 4, done: 3, passed: 2, failed: 1, result: '1' }));
  });

  it('đếm theo Hợp đồng: chỉ dòng đã nhập Chỉ tiêu hoặc Đánh giá, cả 2 khung cảm quan / kỹ thuật', () => {
    const rows = {
      CRITERIA_SENSORY: [{ CRITERIA_NAME: 'Màu', CRITERIA_RESULT: '0' }, {}],
      CRITERIA_TECH: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_RESULT: '1' }, { CRITERIA_RESULT: '' }],
    };
    expect(summarizeQuality(rows, 'CONTRACT')).toEqual(jasmine.objectContaining({ total: 2, done: 2, passed: 1, failed: 1 }));
  });
});

import { cleanInspectionTimes, qualityLabStyleDocApplies, QUALITY_INSPECTION_TIMES_NOTICE } from './quality-document-policy.util';

describe('Lần kiểm tra của Phiếu kiểm tra chất lượng', () => {
  it('cleanInspectionTimes: chỉ giữ chữ số, tối đa 3 ký tự, báo có ký tự bị loại', () => {
    expect(cleanInspectionTimes('12')).toEqual({ value: '12', stripped: false });
    expect(cleanInspectionTimes('')).toEqual({ value: '', stripped: false });
    expect(cleanInspectionTimes(null)).toEqual({ value: '', stripped: false });
    expect(cleanInspectionTimes('1a2')).toEqual({ value: '12', stripped: true });
    expect(cleanInspectionTimes('abc')).toEqual({ value: '', stripped: true });
    expect(cleanInspectionTimes('1.5')).toEqual({ value: '15', stripped: true });
    expect(cleanInspectionTimes('-3')).toEqual({ value: '3', stripped: true });
    expect(cleanInspectionTimes('1234')).toEqual({ value: '123', stripped: true });
    expect(cleanInspectionTimes(7)).toEqual({ value: '7', stripped: false });
  });

  it('thông báo đúng chữ md; PKTCL dùng chung hành vi form của Phiếu kiểm nghiệm, chứng từ khác không', () => {
    expect(QUALITY_INSPECTION_TIMES_NOTICE).toBe('Lần kiểm tra chỉ được nhập số (0-9), không nhập chữ hoặc ký tự.');
    expect(qualityLabStyleDocApplies('PKTCL')).toBeTrue();
    expect(qualityLabStyleDocApplies(' pktcl ')).toBeTrue();
    expect(qualityLabStyleDocApplies('PKNCL')).toBeFalse();
    expect(qualityLabStyleDocApplies('BBKTNQ')).toBeFalse();
    expect(qualityLabStyleDocApplies(undefined)).toBeFalse();
  });
});

describe('Phiếu kiểm tra chất lượng — các ca biên của hàm dùng chung', () => {
  it('qualityKind: nhận HANDOVER, bỏ qua loại lạ và ruleParam hỏng', () => {
    const rule = (ruleParam: string) => ({ rules: [{ fieldKey: 'DOC_NO', ruleKind: 'QUALITY_POLICY', ruleParam }] });
    expect(qualityKind(rule('{"kind":"HANDOVER"}'))).toBe('HANDOVER');
    expect(qualityKind(rule('{"kind":"OTHER"}'))).toBeNull();
    expect(qualityKind(rule('không phải JSON'))).toBeNull();
    expect(qualityKind(null)).toBeNull();
  });

  it('summarizeQuality: đánh giá đủ và đều Đạt ⇒ kết quả Đạt (0)', () => {
    expect(summarizeQuality({ CRITERIA: [{ CRITERIA_RESULT: '0' }, { CRITERIA_RESULT: '0' }] }, 'STANDARD')).toEqual({
      total: 2,
      done: 2,
      passed: 2,
      failed: 0,
      result: '0',
    });
  });

  it('summarizeQuality: chưa có lưới nào ⇒ đếm 0, chưa có kết quả', () => {
    expect(summarizeQuality({}, 'STANDARD')).toEqual({ total: 0, done: 0, passed: 0, failed: 0, result: '' });
    expect(summarizeQuality({}, 'CONTRACT')).toEqual({ total: 0, done: 0, passed: 0, failed: 0, result: '' });
  });

  it('summarizeQuality theo Quy chuẩn chỉ đọc lưới CRITERIA, theo Hợp đồng chỉ đọc 2 lưới cảm quan / kỹ thuật', () => {
    const rows = {
      CRITERIA: [{ CRITERIA_RESULT: '1' }],
      CRITERIA_SENSORY: [{ CRITERIA_NAME: 'Màu', CRITERIA_RESULT: '0' }],
    };
    expect(summarizeQuality(rows, 'STANDARD')).toEqual(jasmine.objectContaining({ total: 1, failed: 1 }));
    expect(summarizeQuality(rows, 'CONTRACT')).toEqual(jasmine.objectContaining({ total: 1, passed: 1, failed: 0 }));
  });

  it('qualityLocationComplete: ô chỉ có khoảng trắng coi như chưa chọn', () => {
    expect(qualityLocationComplete({ WAREHOUSE_ID: '1', STOREHOUSE_ID: '2', COMPARTMENT_ID: '3', LOT_ID: '  ' })).toBeFalse();
  });

  it('qualityStandardHintApplies: mã có khoảng trắng hai đầu vẫn nhận', () => {
    expect(qualityStandardHintApplies(' PKTCL ', { CRITERIA_BASIS: 'STANDARD' }, [])).toBeTrue();  });
});

describe('md 08 — ô tìm Số hợp đồng', () => {
  const options = [
    { value: 'HD-01/2026/VTTB', label: 'HD-01/2026/VTTB - 01/10/2026 - Mua xuồng cao tốc' },
    { value: 'HD-02/2026/VTTB', label: 'HD-02/2026/VTTB - Nhà bạt cứu sinh' },
    { value: 'HD-03', label: 'HD-03' },
  ];

  it('gợi ý khớp chứa, bỏ dấu theo số hoặc trích yếu; rỗng ⇒ đầu danh sách, tối đa giới hạn', () => {
    expect(qualityVtContractSuggestions(options, 'xuong').map((o) => o.value)).toEqual(['HD-01/2026/VTTB']);
    expect(qualityVtContractSuggestions(options, 'NHA BAT').map((o) => o.value)).toEqual(['HD-02/2026/VTTB']);
    expect(qualityVtContractSuggestions(options, '02/2026').map((o) => o.value)).toEqual(['HD-02/2026/VTTB']);
    expect(qualityVtContractSuggestions(options, '', 2)).toHaveSize(2);
  });

  it('dòng thứ hai "Ngày lập — Trích yếu" tách từ nhãn nguồn', () => {
    expect(qualityVtContractDetail(options[0])).toBe('01/10/2026 — Mua xuồng cao tốc');
    expect(qualityVtContractDetail(options[1])).toBe('Nhà bạt cứu sinh');
    expect(qualityVtContractDetail(options[2])).toBe('');
  });
});

describe('md 08 — ký số theo từng chân', () => {
  const steps = qualityVtSignSteps([
    { stepKey: 'BBCT_k1', stepName: 'NGƯỜI LẬP', signRole: 'CREATOR' },
    { stepKey: 'BBCT_k2', stepName: 'TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN', signRole: 'QUALITY_HEAD' },
  ]);

  it('tên khung theo vai ký, popup ghi chân kế tiếp k/n', () => {
    expect(steps[0].name).toBe('NGƯỜI LẬP (PHÒNG KỸ THUẬT BẢO QUẢN)');
    expect(qualityVtSignLabel(qualityVtSignProgress(steps, []))).toBe('Ký chân: NGƯỜI LẬP (PHÒNG KỸ THUẬT BẢO QUẢN) (1/2)');
    const half = qualityVtSignProgress(steps, [{ signRole: 'BBCT_k1', signResult: 'SIGNED' }]);
    expect(qualityVtSignLabel(half)).toBe('Ký chân: TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN (2/2)');
    expect(qualityVtSignLabel(qualityVtSignProgress([], []))).toBeNull();
  });

  it('câu báo sau khi ký: còn chân chờ ký / ký đủ', () => {
    const before = qualityVtSignProgress(steps, []);
    const after = qualityVtSignProgress(steps, [{ signRole: 'BBCT_k1', signResult: 'SIGNED' }]);
    expect(qualityVtSignedMessage(before, after, false)).toBe(
      'Đã ký số chân "NGƯỜI LẬP (PHÒNG KỸ THUẬT BẢO QUẢN)" (1/2). Còn chờ ký: TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN — biên bản vẫn ở trạng thái Chờ duyệt.',
    );
    const done = qualityVtSignProgress(steps, [
      { signRole: 'BBCT_k1', signResult: 'SIGNED' },
      { signRole: 'BBCT_k2', signResult: 'SIGNED' },
    ]);
    expect(qualityVtSignedMessage(after, done, true)).toBe('Đã ký đủ 2/2 chân ký — biên bản chuyển trạng thái Đã duyệt.');
  });
});

describe('md 08 R3 — người gửi duyệt phải là chân ký đầu', () => {
  const token = (payload: object) =>
    `h.${btoa(String.fromCodePoint(...new TextEncoder().encode(JSON.stringify(payload)))).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, '')}.s`;

  it('đọc preferred_username từ access token; token hỏng ⇒ null', () => {
    expect(accessTokenUsername(token({ preferred_username: 'canbo.ktbq', name: 'Nguyễn Văn Á' }))).toBe('canbo.ktbq');
    expect(accessTokenUsername(token({ sub: 'x' }))).toBeNull();
    expect(accessTokenUsername('abc')).toBeNull();
    expect(accessTokenUsername(null)).toBeNull();
  });

  it('chân đầu đã có người khác người đăng nhập ⇒ không gửi được; đúng người / chưa xác định ⇒ cho gửi', () => {
    expect(qualityVtFirstSignerMismatch({ defaultUsername: 'canbo.ktbq', defaultCandidates: [] }, 'CanBo.KTBQ')).toBeFalse();
    expect(qualityVtFirstSignerMismatch({ defaultUsername: 'canbo.ktbq', chosenUsername: 'nguoi.khac' }, 'canbo.ktbq')).toBeTrue();
    expect(qualityVtFirstSignerMismatch({ defaultUsername: null, defaultCandidates: ['a', 'b'] }, 'c')).toBeTrue();
    expect(qualityVtFirstSignerMismatch({ defaultUsername: null, defaultCandidates: ['a', 'c'] }, 'c')).toBeFalse();
    expect(qualityVtFirstSignerMismatch({ defaultUsername: null, defaultCandidates: [] }, 'c')).toBeFalse();
    expect(qualityVtFirstSignerMismatch(undefined, 'c')).toBeFalse();
    expect(qualityVtFirstSignerMismatch({ defaultUsername: 'a' }, null)).toBeFalse();
  });

  it('câu báo theo chức vụ người lập', () => {
    expect(qualityVtNoSignerMessage('Thủ kho')).toBe('Không gửi duyệt được: chức vụ "Thủ kho" của người lập không có chân ký trong biên bản này.');
    expect(qualityVtNoSignerMessage(null)).toBe('Không gửi duyệt được: người lập không có chân ký trong biên bản này.');
  });
});

describe('Phiếu kiểm tra chất lượng: Theo biên bản bàn giao hồ sơ số', () => {
  it('chỉ gắn riêng PKTCL, chứng từ khác không bị ảnh hưởng', () => {
    expect(qualityHandoverRefApplies('PKTCL')).toBeTrue();
    expect(qualityHandoverRefApplies(' pktcl ')).toBeTrue();
    for (const code of ['PKNCL', 'BBLM', 'BBBGHSO', '', null, undefined]) {
      expect(qualityHandoverRefApplies(code)).toBeFalse();
    }
  });
});
