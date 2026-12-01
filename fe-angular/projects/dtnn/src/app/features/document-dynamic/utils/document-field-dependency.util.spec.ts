import {
  buildDependencyParams,
  evaluateApplyWhen,
  evaluateDefaultExpr,
  evaluateGridCellReadonly,
  evaluateReadonlyWhen,
  evaluateVisibleWhen,
  expressionMentions,
  isAggregateDefaultExpr,
  isAlwaysHidden,
  isSumDefaultExprFor,
  optionalFieldKeys,
  parseFieldKeys,
  validateConditionExpression,
  validateDefaultExpression,
  isGridLockedByCondition,
} from './document-field-dependency.util';

/** Biểu thức bám cấu hình Phiếu xuất kho (DOC_TYPE PXK) trên DB DEV 02/10. */
const VT_XBAN = "GOODS_CLASS = 'VT' AND METHOD = 'XUAT_XBAN'";
const KNCL = `GOODS_CLASS = 'LTM' OR (${VT_XBAN})`;

describe('document-field-dependency.util', () => {
  describe('parseFieldKeys', () => {
    it('tách theo dấu phẩy, bỏ khoảng trắng và phần rỗng', () => {
      expect(parseFieldKeys(' PROCESS_INSTANCE_ID , ORDER_NO,')).toEqual(['PROCESS_INSTANCE_ID', 'ORDER_NO']);
      expect(parseFieldKeys(null)).toEqual([]);
      expect(parseFieldKeys('')).toEqual([]);
    });

    it('normalizes optional parents to actual keys for values and dependency changes', () => {
      expect(parseFieldKeys(' DECISION_NO, ORDER_NO? , CONTRACT_NO ?, ?, ,')).toEqual(['DECISION_NO', 'ORDER_NO', 'CONTRACT_NO']);
      expect([...optionalFieldKeys(' DECISION_NO, ORDER_NO? , CONTRACT_NO ?, ?, ORDER_NO? ')]).toEqual(['ORDER_NO', 'CONTRACT_NO']);
      expect([...optionalFieldKeys(null)]).toEqual([]);
    });
  });

  describe('buildDependencyParams', () => {
    it('đủ ô cha ⇒ mỗi ô một tham số dạng chuỗi', () => {
      expect(buildDependencyParams(['STOREHOUSE_ID', 'PROCESS_INSTANCE_ID'], { STOREHOUSE_ID: 16, PROCESS_INSTANCE_ID: 'pi-1' }))
        .toEqual({ STOREHOUSE_ID: '16', PROCESS_INSTANCE_ID: 'pi-1' });
    });

    it('thiếu một ô cha (null / rỗng / khoảng trắng) ⇒ null, không được gọi với tham số rỗng', () => {
      expect(buildDependencyParams(['A', 'B'], { A: 'x', B: null })).toBeNull();
      expect(buildDependencyParams(['A'], { A: '' })).toBeNull();
      expect(buildDependencyParams(['A'], { A: '   ' })).toBeNull();
      expect(buildDependencyParams(['A'], {})).toBeNull();
    });

    it('không có ô cha ⇒ tham số rỗng (vẫn gọi)', () => {
      expect(buildDependencyParams([], {})).toEqual({});
    });

    it('omits empty optional parents but still blocks when a required parent is empty', () => {
      const dependsOn = 'DECISION_NO,ORDER_NO?,CONTRACT_NO?,WAREHOUSE_ID?';
      const keys = parseFieldKeys(dependsOn);
      const optional = optionalFieldKeys(dependsOn);
      for (const blank of [undefined, null, '', '  ', []]) {
        expect(buildDependencyParams(keys, { DECISION_NO: 'QD-1', ORDER_NO: blank }, optional)).toEqual({ DECISION_NO: 'QD-1' });
        expect(buildDependencyParams(keys, { DECISION_NO: blank, ORDER_NO: 'LNK-1' }, optional)).toBeNull();
      }
    });

    it('sends populated optional parents under bare keys and preserves valid falsy and array values', () => {
      const dependsOn = 'A,B?,C?,D?';
      expect(buildDependencyParams(parseFieldKeys(dependsOn), { A: 'x', B: 0, C: false, D: [8, 9] }, optionalFieldKeys(dependsOn)))
        .toEqual({ A: 'x', B: '0', C: 'false', D: '8,9' });
    });

    it('allows an entirely optional source before a process instance exists', () => {
      const dependsOn = 'DIRECTION?,PROCESS_INSTANCE_ID?';
      expect(buildDependencyParams(parseFieldKeys(dependsOn), {}, optionalFieldKeys(dependsOn))).toEqual({});
      expect(buildDependencyParams(parseFieldKeys(dependsOn), { DIRECTION: 'IMPORT' }, optionalFieldKeys(dependsOn)))
        .toEqual({ DIRECTION: 'IMPORT' });
    });
  });

  describe('evaluateVisibleWhen', () => {
    it('rỗng ⇒ hiện', () => {
      expect(evaluateVisibleWhen(null, {})).toBeTrue();
      expect(evaluateVisibleWhen('  ', {})).toBeTrue();
    });

    it('3 ô nhánh Vật tư × Xuất bán', () => {
      expect(evaluateVisibleWhen(VT_XBAN, { GOODS_CLASS: 'VT', METHOD: 'XUAT_XBAN' })).toBeTrue();
      expect(evaluateVisibleWhen(VT_XBAN, { GOODS_CLASS: 'VT', METHOD: 'XUAT_BHANH' })).toBeFalse();
      expect(evaluateVisibleWhen(VT_XBAN, { GOODS_CLASS: 'LTM', METHOD: 'XUAT_XBAN' })).toBeFalse();
    });

    it('Phiếu KNCL hiện ở LT/Muối mọi hình thức và VT × Xuất bán, ẩn ở VT hình thức khác', () => {
      expect(evaluateVisibleWhen(KNCL, { GOODS_CLASS: 'LTM', METHOD: 'XUAT_CTRO' })).toBeTrue();
      expect(evaluateVisibleWhen(KNCL, { GOODS_CLASS: 'VT', METHOD: 'XUAT_XBAN' })).toBeTrue();
      expect(evaluateVisibleWhen(KNCL, { GOODS_CLASS: 'VT', METHOD: 'XUAT_SCHUA' })).toBeFalse();
    });

    it('AND ưu tiên hơn OR; NOT; !=, <>, IN, NOT IN', () => {
      expect(evaluateVisibleWhen("A = '1' OR B = '1' AND C = '1'", { A: '1', B: '0', C: '0' })).toBeTrue();
      expect(evaluateVisibleWhen("NOT A = '1'", { A: '1' })).toBeFalse();
      expect(evaluateVisibleWhen("A != '1'", { A: '2' })).toBeTrue();
      expect(evaluateVisibleWhen("A <> '1'", { A: '1' })).toBeFalse();
      expect(evaluateVisibleWhen("A IN ('x', 'y')", { A: 'y' })).toBeTrue();
      expect(evaluateVisibleWhen("A NOT IN ('x', 'y')", { A: 'y' })).toBeFalse();
    });

    it('so sánh theo chuỗi: số trong ngữ cảnh khớp hằng số', () => {
      expect(evaluateVisibleWhen("INSPECTION_KIND = '2'", { INSPECTION_KIND: 2 })).toBeTrue();
    });

    it('ô chưa có giá trị so như chuỗi rỗng', () => {
      expect(evaluateVisibleWhen("GOODS_CLASS = 'VT'", {})).toBeFalse();
      expect(evaluateVisibleWhen("GOODS_CLASS != 'VT'", {})).toBeTrue();
    });

    it('phân biệt màn quản lý chất lượng với màn quy trình', () => {
      const expr = "ENTRY_SOURCE = 'QUALITY' AND FORM_MODE = 'CREATE'";
      expect(evaluateVisibleWhen(expr, { ENTRY_SOURCE: 'QUALITY', FORM_MODE: 'CREATE' })).toBeTrue();
      expect(evaluateVisibleWhen(expr, { ENTRY_SOURCE: 'WORKFLOW', FORM_MODE: 'CREATE' })).toBeFalse();
    });

    it('biểu thức hỏng ⇒ HIỆN (không ẩn nhầm ô bắt buộc)', () => {
      spyOn(console, 'warn');
      expect(evaluateVisibleWhen("GOODS_CLASS = ", {})).toBeTrue();
      expect(evaluateVisibleWhen("(A = '1'", { A: '0' })).toBeTrue();
      expect(evaluateVisibleWhen("A = '1' )", { A: '0' })).toBeTrue();
    });

    it("hằng chuỗi có dấu nháy kép ''", () => {
      expect(evaluateVisibleWhen("A = 'O''Brien'", { A: "O'Brien" })).toBeTrue();
    });
  });

  describe('evaluateApplyWhen (dấu * của luật REQUIRED có điều kiện)', () => {
    const cond = "DECISION_KIND = 'CAP_TREN'";

    it('chưa chọn loại quyết định ⇒ điều kiện sai (không bắt buộc)', () => {
      expect(evaluateApplyWhen(cond, {})).toBeFalse();
      expect(evaluateApplyWhen(cond, { DECISION_KIND: null })).toBeFalse();
      expect(evaluateApplyWhen(cond, { DECISION_KIND: '' })).toBeFalse();
    });

    it('chọn đúng giá trị ⇒ bắt buộc; đổi sang giá trị khác ⇒ hết bắt buộc', () => {
      expect(evaluateApplyWhen(cond, { DECISION_KIND: 'CAP_TREN' })).toBeTrue();
      expect(evaluateApplyWhen(cond, { DECISION_KIND: 'KHAC' })).toBeFalse();
    });

    it('không có điều kiện ⇒ luôn áp', () => {
      expect(evaluateApplyWhen(null, {})).toBeTrue();
      expect(evaluateApplyWhen('  ', {})).toBeTrue();
    });
  });

  describe('isAlwaysHidden', () => {
    it("chỉ đúng với 'FALSE' (không phân biệt hoa thường)", () => {
      expect(isAlwaysHidden('FALSE')).toBeTrue();
      expect(isAlwaysHidden(' false ')).toBeTrue();
      expect(isAlwaysHidden("A = 'FALSE'")).toBeFalse();
      expect(isAlwaysHidden(null)).toBeFalse();
    });
  });

  describe('READONLY_WHEN', () => {
    it('dùng cùng ngữ pháp điều kiện và hỗ trợ ALWAYS', () => {
      expect(evaluateReadonlyWhen('ALWAYS', {})).toBeTrue();
      expect(evaluateReadonlyWhen("STATUS != 'DRAFT'", { STATUS: 'APPROVED' })).toBeTrue();
      expect(evaluateReadonlyWhen("STATUS != 'DRAFT'", { STATUS: 'DRAFT' })).toBeFalse();
      expect(evaluateReadonlyWhen(null, {})).toBeFalse();
    });

    it('biểu thức lỗi không khoá nhầm trường', () => {
      spyOn(console, 'warn');
      expect(evaluateReadonlyWhen('STATUS =', { STATUS: 'DRAFT' })).toBeFalse();
    });
  });

  describe('READONLY_WHEN của cột lưới (đầu form gộp dòng)', () => {
    it('cột không khai biểu thức không đụng tới ngữ cảnh đầu form', () => {
      const header = jasmine.createSpy('header').and.returnValue({});
      expect(evaluateGridCellReadonly(null, header, {})).toBeFalse();
      expect(evaluateGridCellReadonly('  ', header, {})).toBeFalse();
      expect(evaluateGridCellReadonly('ALWAYS', header, {})).toBeTrue();
      expect(header).not.toHaveBeenCalled();
    });

    it('điều kiện theo giá trị đầu form', () => {
      expect(evaluateGridCellReadonly("STATUS != 'DRAFT'", () => ({ STATUS: 'APPROVED' }), {})).toBeTrue();
      expect(evaluateGridCellReadonly("STATUS != 'DRAFT'", () => ({ STATUS: 'DRAFT' }), {})).toBeFalse();
    });

    it('điều kiện theo cột cùng dòng; khoá của dòng ghi đè khoá đầu form', () => {
      expect(evaluateGridCellReadonly("LINE_TYPE = 'AUTO'", () => ({}), { LINE_TYPE: 'AUTO' })).toBeTrue();
      expect(evaluateGridCellReadonly("LINE_TYPE = 'AUTO'", () => ({}), { LINE_TYPE: 'MANUAL' })).toBeFalse();
      expect(evaluateGridCellReadonly("KIND = 'A'", () => ({ KIND: 'A' }), { KIND: 'B' })).toBeFalse();
    });

    it('biểu thức lỗi không khoá nhầm ô', () => {
      spyOn(console, 'warn');
      expect(evaluateGridCellReadonly('STATUS =', () => ({ STATUS: 'DRAFT' }), {})).toBeFalse();
    });
  });

  describe('DEFAULT_EXPR', () => {
    const grids = {
      GOODS: [
        { AMOUNT: 10, GOODS_ID: 'A' },
        { AMOUNT: '20.5', GOODS_ID: 'A' },
        { AMOUNT: 'không phải số', GOODS_ID: 'B' },
      ],
    };

    it('tính đủ ba hàm tổng hợp đã đặc tả', () => {
      expect(evaluateDefaultExpr('ROW_COUNT(GOODS)', {}, grids)).toBe(3);
      expect(evaluateDefaultExpr('SUM(GOODS.AMOUNT)', {}, grids)).toBe(30.5);
      expect(evaluateDefaultExpr('COUNT_DISTINCT(GOODS.GOODS_ID)', {}, grids)).toBe(2);
    });

    it('cộng số và chuỗi có dấu phân tách, bỏ qua giá trị không phải số', () => {
      const values = { GOODS: [
        { QTY: 2 }, { QTY: '1,234.5' }, { QTY: -3 }, { QTY: null },
        { QTY: 'invalid' }, { QTY: Number.POSITIVE_INFINITY }, { QTY: true }, {},
      ] };
      expect(evaluateDefaultExpr('SUM(GOODS.QTY)', {}, values)).toBe(1233.5);
    });

    it('hỗ trợ hằng số và sao chép FIELD_KEY', () => {
      expect(evaluateDefaultExpr("'DRAFT'", {}, {})).toBe('DRAFT');
      expect(evaluateDefaultExpr('12.5', {}, {})).toBe(12.5);
      expect(evaluateDefaultExpr('TRUE', {}, {})).toBeTrue();
      expect(evaluateDefaultExpr('SOURCE_FIELD', { SOURCE_FIELD: 'x' }, {})).toBe('x');
    });

    it('nhận diện biểu thức tổng hợp và cột tổng', () => {
      expect(isAggregateDefaultExpr('SUM(GOODS.AMOUNT)')).toBeTrue();
      expect(isSumDefaultExprFor('SUM(GOODS.AMOUNT)', 'goods', 'amount')).toBeTrue();
      expect(isSumDefaultExprFor('COUNT_DISTINCT(GOODS.AMOUNT)', 'GOODS', 'AMOUNT')).toBeFalse();
    });
  });

  describe('kiểm tra cú pháp cấu hình', () => {
    it('báo lỗi điều kiện sai và nhận ALWAYS cho READONLY_WHEN', () => {
      expect(validateConditionExpression("A = '1' AND B IN ('x', 'y')")).toBeNull();
      expect(validateConditionExpression('ALWAYS', true)).toBeNull();
      expect(validateConditionExpression('A =')).not.toBeNull();
    });

    it('báo lỗi DEFAULT_EXPR sai chữ ký hàm', () => {
      expect(validateDefaultExpression('SUM(GOODS.AMOUNT)')).toBeNull();
      expect(validateDefaultExpression('ROW_COUNT(GOODS)')).toBeNull();
      expect(validateDefaultExpression('SUM(GOODS)')).not.toBeNull();
      expect(validateDefaultExpression('ROW_COUNT(GOODS.AMOUNT)')).not.toBeNull();
    });
  });

  describe('expressionMentions (APPLY_WHEN có nhắc biến STEP không)', () => {
    it('nhận định danh ở mọi vị trí, không phân biệt hoa thường', () => {
      expect(expressionMentions("STEP = 'SUBMIT'", 'STEP')).toBeTrue();
      expect(expressionMentions("step <> 'SAVE'", 'STEP')).toBeTrue();
      expect(expressionMentions("CRITERIA_BASIS = 'STANDARD' AND NOT STEP IN ('SAVE')", 'STEP')).toBeTrue();
      expect(expressionMentions("(A = '1' OR STEP NOT IN ('SAVE', 'X'))", 'STEP')).toBeTrue();
    });

    it('chữ trong dấu nháy, tên khoá khác, biểu thức rỗng hoặc không đọc được không tính', () => {
      expect(expressionMentions("NAME = 'STEP'", 'STEP')).toBeFalse();
      expect(expressionMentions("STEPS = '1' AND MY_STEP = '2'", 'STEP')).toBeFalse();
      expect(expressionMentions("DIRECTION='IMPORT'", 'STEP')).toBeFalse();
      expect(expressionMentions('', 'STEP')).toBeFalse();
      expect(expressionMentions(null, 'STEP')).toBeFalse();
      expect(expressionMentions(undefined, 'STEP')).toBeFalse();
      expect(expressionMentions('STEP = $', 'STEP')).toBeFalse();
    });
  });
});

describe('FIRST_ROW (cột danh sách lấy từ dòng đầu của bảng, backend tính)', () => {
  it('giao diện không tự tính: evaluateDefaultExpr trả undefined để không ghi đè giá trị', () => {
    expect(evaluateDefaultExpr('FIRST_ROW(HANDOVER_REPS.MEMBER_NAME)', {}, {})).toBeUndefined();
    expect(evaluateDefaultExpr(' first_row( LAB_REPS.MEMBER_NAME , LAB_REPS.MEMBER_ORG ) ', {}, {})).toBeUndefined();
  });

  it('màn cấu hình chấp nhận FIRST_ROW dạng 1 hoặc 2 cột, từ chối dạng sai', () => {
    expect(validateDefaultExpression('FIRST_ROW(HANDOVER_REPS.MEMBER_NAME)')).toBeNull();
    expect(validateDefaultExpression('FIRST_ROW(LAB_REPS.MEMBER_NAME, LAB_REPS.MEMBER_ORG)')).toBeNull();
    expect(validateDefaultExpression('FIRST_ROW(LAB_REPS)')).not.toBeNull();
    expect(validateDefaultExpression('FIRST_ROW()')).not.toBeNull();
  });
});

describe('evaluateDefaultExpr — NOW (ô ngày giờ, checklist xuất hàng 1.10)', () => {
  it('NOW là thời điểm hiện tại, bỏ giây', () => {
    const before = Date.now();
    const value = evaluateDefaultExpr('NOW', {}, {}) as Date;

    expect(value instanceof Date).toBeTrue();
    expect(value.getSeconds()).toBe(0);
    expect(value.getMilliseconds()).toBe(0);
    expect(value.getTime()).toBeLessThanOrEqual(Date.now());
    expect(value.getTime()).toBeGreaterThan(before - 60_000);
  });

  it('TODAY vẫn là 00:00 của hôm nay', () => {
    const value = evaluateDefaultExpr('TODAY', {}, {}) as Date;

    expect(value.getHours()).toBe(0);
    expect(value.getMinutes()).toBe(0);
  });
});

describe('WORDS(FIELD[, unit]) — ô Bằng chữ (md bang-ke-can-hang.md:218, checklist xuất hàng 5.3)', () => {
  it('đọc giá trị số của ô thành chữ kèm đơn vị', () => {
    expect(evaluateDefaultExpr("WORDS(NOSCALE_NET_WEIGHT, 'kilôgam')", { NOSCALE_NET_WEIGHT: 50000 }, {})).toBe(
      'Năm mươi nghìn kilôgam',
    );
  });

  it('không có đơn vị thì chỉ đọc số; nhận cả số dạng chuỗi và khoá viết thường', () => {
    expect(evaluateDefaultExpr('WORDS(NET)', { NET: '40000' }, {})).toBe('Bốn mươi nghìn');
  });

  it('ô nguồn chưa có số thì để trống', () => {
    expect(evaluateDefaultExpr("WORDS(NET, 'kg')", {}, {})).toBe('');
    expect(evaluateDefaultExpr("WORDS(NET, 'kg')", { NET: '' }, {})).toBe('');
  });

  it('được tính lại mỗi khi lưới đổi như biểu thức tổng hợp và hợp lệ ở màn cấu hình', () => {
    expect(isAggregateDefaultExpr("WORDS(NET, 'kg')")).toBeTrue();
    expect(validateDefaultExpression("WORDS(NET, 'kilôgam')")).toBeNull();
    expect(validateDefaultExpression('WORDS(1abc)')).not.toBeNull();  });
});

describe('JOIN_DISTINCT (cột Tên hàng của md 08 — các Danh mục không trùng, backend tính)', () => {
  it('giao diện không tự tính, màn cấu hình chấp nhận đúng dạng GRID.FIELD', () => {
    expect(evaluateDefaultExpr('JOIN_DISTINCT(ATTACHMENT.ATTACH_NOTE)', {}, {})).toBeUndefined();
    expect(validateDefaultExpression('JOIN_DISTINCT(ATTACHMENT.ATTACH_NOTE)')).toBeNull();
    expect(validateDefaultExpression('JOIN_DISTINCT(ATTACHMENT)')).not.toBeNull();
  });
});

describe('isGridLockedByCondition — ẩn thêm/xóa dòng khi lưới khóa toàn bộ (BBNTBQ Tổng hợp, BB_NTBQ.md "Khóa form")', () => {
  const tonghop = () => ({ STAGE_NO: 'TONGHOP' });
  const gd1 = () => ({ STAGE_NO: 'GD1' });
  const cols = [
    { readonlyWhen: "STAGE_NO = 'TONGHOP'" },
    { readonlyWhen: 'ALWAYS' },
    { readonlyWhen: null, visibleWhen: 'false' },
  ];

  it('mọi cột đang hiện đều khóa và có cột khóa theo điều kiện ⇒ khóa', () => {
    expect(isGridLockedByCondition(cols, tonghop)).toBeTrue();
  });

  it('điều kiện sai (Giai đoạn 1) ⇒ không khóa, nút hiện lại', () => {
    expect(isGridLockedByCondition(cols, gd1)).toBeFalse();
  });

  it('còn 1 cột hiện không khai READONLY_WHEN ⇒ không khóa', () => {
    expect(isGridLockedByCondition([...cols, { readonlyWhen: '' }], tonghop)).toBeFalse();
  });

  it('lưới chỉ toàn cột ALWAYS (cấu hình cũ) ⇒ giữ hành vi cũ, không khóa', () => {
    expect(isGridLockedByCondition([{ readonlyWhen: 'ALWAYS' }, { readonlyWhen: 'always' }], tonghop)).toBeFalse();
    expect(isGridLockedByCondition([], tonghop)).toBeFalse();
    expect(isGridLockedByCondition(null, tonghop)).toBeFalse();
  });
});

