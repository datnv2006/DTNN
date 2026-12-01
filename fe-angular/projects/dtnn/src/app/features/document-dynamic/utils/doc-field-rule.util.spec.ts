import type { DocFieldRule } from '@features/category/doc-type/dto/doc-type.dto';
import {
  type DocRuleContext,
  evalAggregate,
  firstHeaderFieldError,
  type GridRowsByKey,
  maxLengthOf,
  RULE_STEP,
  ruleDependencyKeys,
  type RuleStep,
  ruleMentionsStep,
  uniqueSelectColumns,
  validateDocRules,
} from './doc-field-rule.util';

const LABELS: Record<string, string> = {
  NAME: 'Tên',
  QTY: 'Số lượng',
  DOC_DATE: 'Ngày lập',
  SIGN_DATE: 'Ngày ký',
  CODE: 'Mã',
  AMOUNT: 'Tổng',
  GOODS_ID: 'Hàng hóa',
  IS_SIGNER: 'Người ký',
};

function ctx(overrides: Partial<DocRuleContext> = {}): DocRuleContext {
  return {
    attrs: {},
    gridAttrs: {},
    headerKeys: new Set(['NAME', 'DOC_DATE', 'SIGN_DATE', 'CODE', 'AMOUNT']),
    gridFieldKeys: new Set(['QTY', 'GOODS_ID', 'IS_SIGNER']),
    dataTypeOf: (key) => ({ DOC_DATE: 'DATE', SIGN_DATE: 'DATE', QTY: 'NUMBER', AMOUNT: 'NUMBER' })[key],
    labelOf: (key) => LABELS[key] ?? key,
    gridNameOf: (key) => (key === 'GOODS' ? 'Danh sách hàng' : key),
    applyWhenValues: {},
    today: new Date(2026, 9, 13), // 13/10/2026
    ...overrides,
  };
}

const rule = (r: Partial<DocFieldRule> & Pick<DocFieldRule, 'fieldKey' | 'ruleKind'>): DocFieldRule => r;

describe('doc-field-rule.util', () => {
  describe('ô đầu form', () => {
    it('REQUIRED: trống hoặc chỉ khoảng trắng bị báo, có giá trị thì đạt', () => {
      const rules = [rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED' })];
      expect(validateDocRules(rules, ctx({ attrs: { NAME: '   ' } }))[0].message).toBe('Tên không được để trống');
      expect(validateDocRules(rules, ctx({ attrs: {} }))).toHaveSize(1);
      expect(validateDocRules(rules, ctx({ attrs: { NAME: 'A' } }))).toEqual([]);
    });

    it('MIN_LEN / MAX_LEN: đếm ký tự, ô trống không bị báo', () => {
      const rules = [
        rule({ fieldKey: 'CODE', ruleKind: 'MIN_LEN', ruleParam: '3' }),
        rule({ fieldKey: 'CODE', ruleKind: 'MAX_LEN', ruleParam: '5' }),
      ];
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'ab' } })).map((v) => v.message)).toEqual(['Mã phải có ít nhất 3 ký tự']);
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'abcdef' } })).map((v) => v.message)).toEqual(['Mã không được dài quá 5 ký tự']);
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'abcd' } }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ attrs: { CODE: '' } }))).toEqual([]);
    });

    it('REGEX: phải khớp TOÀN BỘ chuỗi; mẫu hỏng không chặn', () => {
      const rules = [rule({ fieldKey: 'CODE', ruleKind: 'REGEX', ruleParam: '[A-Z]{2}\\d+' })];
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'AB12' } }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'xAB12' } }))[0].message).toBe(
        'Mã không đúng định dạng, vui lòng kiểm tra lại',
      );
      expect(validateDocRules([rule({ fieldKey: 'CODE', ruleKind: 'REGEX', ruleParam: '(' })], ctx({ attrs: { CODE: 'x' } }))).toEqual([]);
    });

    it('MIN / MAX số', () => {
      const rules = [
        rule({ fieldKey: 'AMOUNT', ruleKind: 'MIN', ruleParam: '10' }),
        rule({ fieldKey: 'AMOUNT', ruleKind: 'MAX', ruleParam: '100' }),
      ];
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '5' } }))[0].message).toBe('Tổng không được nhỏ hơn 10');
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '101' } }))[0].message).toBe('Tổng không được lớn hơn 100');
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '10' } }))).toEqual([]);
    });

    it('MAX ngày với TODAY: sau hôm nay bị báo kèm ngày hiện tại', () => {
      const rules = [rule({ fieldKey: 'DOC_DATE', ruleKind: 'MAX', ruleParam: 'TODAY' })];
      expect(validateDocRules(rules, ctx({ attrs: { DOC_DATE: '2026-10-14' } }))[0].message).toBe(
        'Ngày lập không được sau ngày hiện tại (13/10/2026)',
      );
      expect(validateDocRules(rules, ctx({ attrs: { DOC_DATE: '2026-10-13' } }))).toEqual([]);
    });

    it('MIN ngày với TODAY-2: lùi quá 2 ngày bị báo kèm ngày giới hạn', () => {
      const rules = [rule({ fieldKey: 'DOC_DATE', ruleKind: 'MIN', ruleParam: 'TODAY-2' })];
      expect(validateDocRules(rules, ctx({ attrs: { DOC_DATE: '2026-10-10' } }))[0].message).toBe(
        'Ngày lập không được trước ngày 11/10/2026',
      );
      expect(validateDocRules(rules, ctx({ attrs: { DOC_DATE: '2026-10-11' } }))).toEqual([]);
    });

    it('COMPARE ngày: Ngày ký phải bằng hoặc sau Ngày lập; ô so sánh trống thì bỏ qua', () => {
      const rules = [rule({ fieldKey: 'SIGN_DATE', ruleKind: 'COMPARE', compareField: 'DOC_DATE', compareOp: 'GTE' })];
      const bad = ctx({ attrs: { SIGN_DATE: '2026-10-01', DOC_DATE: '2026-10-05' } });
      expect(validateDocRules(rules, bad)[0].message).toBe('Ngày ký phải bằng hoặc sau Ngày lập');
      expect(validateDocRules(rules, ctx({ attrs: { SIGN_DATE: '2026-10-05', DOC_DATE: '2026-10-05' } }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ attrs: { SIGN_DATE: '2026-10-01' } }))).toEqual([]);
    });

    it('COMPARE số dùng chữ nhỏ/lớn hơn, nhận cả ký hiệu toán học', () => {
      const rules = [rule({ fieldKey: 'AMOUNT', ruleKind: 'COMPARE', compareField: 'CODE', compareOp: '<' })];
      const c = ctx({ attrs: { AMOUNT: '9', CODE: '5' }, dataTypeOf: (k) => (k === 'AMOUNT' ? 'NUMBER' : undefined) });
      expect(validateDocRules(rules, c)[0].message).toBe('Tổng phải nhỏ hơn Mã');
    });

    it('COMPARE: MSG_KEY nhận giá trị hai ô ({1} ô kiểm, {2} nhãn ô so, {3} giá trị ô so) — câu nêu cả hai số', () => {
      const rules = [
        rule({ fieldKey: 'AMOUNT', ruleKind: 'COMPARE', compareField: 'QTY', compareOp: 'LTE', msgKey: 'm.area' }),
      ];
      const seen: unknown[] = [];
      const c = ctx({
        attrs: { AMOUNT: '90.50', QTY: '80.00' },
        translateMessage: (key, label, args) => {
          seen.push(args);
          return `${label} (${args?.[0]}) > ${args?.[1]} (${args?.[2]})`;
        },
      });
      expect(validateDocRules(rules, c)[0].message).toBe('Tổng (90.5) > Số lượng (80)');
      expect(seen).toEqual([['90.5', 'Số lượng', '80']]);
      // Luật khác không có tham số
      const req = [rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', msgKey: 'x' })];
      validateDocRules(req, ctx({ translateMessage: (_k, _l, args) => (seen.push(args), null) }));
      expect(seen[1]).toEqual([]);
    });

    it('APPLY_WHEN: luật chỉ áp khi biểu thức đúng', () => {
      const rules = [rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "DIRECTION = 'EXPORT'" })];
      expect(validateDocRules(rules, ctx({ applyWhenValues: { DIRECTION: 'IMPORT' } }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ applyWhenValues: { DIRECTION: 'EXPORT' } }))).toHaveSize(1);
    });

    it('ô đang ẩn theo VISIBLE_WHEN không bị kiểm luật', () => {
      const rules = [rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED' })];
      expect(validateDocRules(rules, ctx({ hiddenHeaderKeys: new Set(['NAME']) }))).toEqual([]);
    });

    it('SEVERITY=WARN sinh cảnh báo thay vì lỗi; MSG_KEY dịch được thì dùng câu đó', () => {
      const rules = [rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', severity: 'WARN', msgKey: 'x.required' })];
      const translated = validateDocRules(rules, ctx({ translateMessage: (key, label) => (key === 'x.required' ? `Hãy nhập ${label}` : null) }));
      expect(translated).toEqual([{ severity: 'WARN', fieldKey: 'NAME', message: 'Hãy nhập Tên' }]);
      const fallback = validateDocRules(rules, ctx({ translateMessage: () => null }));
      expect(fallback[0].message).toBe('Tên không được để trống');
    });

    it('UNIQUE ở ô đầu form không kiểm phía FE (cần so với chứng từ khác)', () => {
      const rules = [rule({ fieldKey: 'CODE', ruleKind: 'UNIQUE' })];
      expect(validateDocRules(rules, ctx({ attrs: { CODE: 'A' } }))).toEqual([]);
    });
  });

  describe('cột lưới', () => {
    const grid = { GOODS: [{ QTY: '2', GOODS_ID: '1' }, { QTY: '', GOODS_ID: '1' }, { QTY: '0', GOODS_ID: '3' }] };

    it('luật áp cho TỪNG dòng và báo đúng vị trí ô', () => {
      const rules = [rule({ fieldKey: 'QTY', ruleKind: 'REQUIRED' }), rule({ fieldKey: 'QTY', ruleKind: 'MIN', ruleParam: '1' })];
      expect(validateDocRules(rules, ctx({ gridAttrs: grid })).map((v) => v.message)).toEqual([
        'Số lượng (bảng Danh sách hàng, dòng 2) không được để trống',
        'Số lượng (bảng Danh sách hàng, dòng 3) không được nhỏ hơn 1',
      ]);
    });

    it('GRID_KEY của luật giới hạn đúng lưới', () => {
      const rules = [rule({ fieldKey: 'QTY', gridKey: 'OTHER', ruleKind: 'REQUIRED' })];
      expect(validateDocRules(rules, ctx({ gridAttrs: grid }))).toEqual([]);
    });

    it('UNIQUE trong lưới: báo dòng trùng, hỗ trợ tổ hợp cột', () => {
      const single = [rule({ fieldKey: 'GOODS_ID', ruleKind: 'UNIQUE' })];
      expect(validateDocRules(single, ctx({ gridAttrs: grid })).map((v) => v.message)).toEqual([
        'Hàng hóa (bảng Danh sách hàng, dòng 2) trùng với dòng 1',
      ]);
      const composite = [rule({ fieldKey: 'GOODS_ID', ruleKind: 'UNIQUE', ruleParam: 'GOODS_ID,QTY' })];
      expect(validateDocRules(composite, ctx({ gridAttrs: grid }))).toEqual([]);
    });

    it('EXPR so ngưỡng trên lưới: tối đa một người ký', () => {
      const rules = [rule({ fieldKey: 'IS_SIGNER', ruleKind: 'EXPR', ruleParam: 'SUM(GOODS.IS_SIGNER) <= 1' })];
      const two = { GOODS: [{ IS_SIGNER: '1' }, { IS_SIGNER: '1' }] };
      expect(validateDocRules(rules, ctx({ gridAttrs: two }))[0].message).toBe(
        'Tổng Người ký trong bảng Danh sách hàng phải nhỏ hơn hoặc bằng 1 (hiện là 2)',
      );
      expect(validateDocRules(rules, ctx({ gridAttrs: { GOODS: [{ IS_SIGNER: '1' }] } }))).toEqual([]);
    });
  });

  describe('EXPR đầu form', () => {
    it('FIELD = SUM(...): phải bằng tổng của lưới', () => {
      const rules = [rule({ fieldKey: 'AMOUNT', ruleKind: 'EXPR', ruleParam: 'AMOUNT = SUM(GOODS.QTY)' })];
      const gridAttrs = { GOODS: [{ QTY: '2' }, { QTY: '3' }] };
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '4' }, gridAttrs }))[0].message).toBe(
        'Tổng phải bằng 5 (tổng Số lượng trong bảng Danh sách hàng)',
      );
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '5' }, gridAttrs }))).toEqual([]);
    });

    it('FIELD >= HÀM(...): ">=" không bị tách ở dấu "=" — lưu dở được khi chưa đủ, vượt thì báo (vòng 8 Q17)', () => {
      const rules = [rule({ fieldKey: 'AMOUNT', ruleKind: 'EXPR', ruleParam: 'AMOUNT >= ROW_COUNT(GOODS)' })];
      const gridAttrs = { GOODS: [{ QTY: '1' }, { QTY: '1' }, { QTY: '1' }] };
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '5' }, gridAttrs }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '3' }, gridAttrs }))).toEqual([]);
      expect(validateDocRules(rules, ctx({ attrs: { AMOUNT: '2' }, gridAttrs }))[0].message).toBe(
        'Tổng phải lớn hơn hoặc bằng 3 (số dòng của bảng Danh sách hàng)',
      );
      // Ô trống: để luật REQUIRED báo, EXPR không so
      expect(validateDocRules(rules, ctx({ attrs: {}, gridAttrs }))).toEqual([]);
    });

    it('FIELD <= / < / > HÀM(...)', () => {
      const gridAttrs = { GOODS: [{ QTY: '2' }, { QTY: '3' }] };
      const check = (expr: string, amount: string) =>
        validateDocRules([rule({ fieldKey: 'AMOUNT', ruleKind: 'EXPR', ruleParam: expr })], ctx({ attrs: { AMOUNT: amount }, gridAttrs }));
      expect(check('AMOUNT <= SUM(GOODS.QTY)', '5')).toEqual([]);
      expect(check('AMOUNT <= SUM(GOODS.QTY)', '6')[0].message).toBe('Tổng phải nhỏ hơn hoặc bằng 5 (tổng Số lượng trong bảng Danh sách hàng)');
      expect(check('AMOUNT < SUM(GOODS.QTY)', '5')).toHaveSize(1);
      expect(check('AMOUNT > SUM(GOODS.QTY)', '6')).toEqual([]);
      expect(check('AMOUNT > SUM(GOODS.QTY)', '5')).toHaveSize(1);
    });

    it('evalAggregate: ROW_COUNT / SUM / COUNT_DISTINCT, hàm lạ trả null', () => {
      const gridAttrs = { G: [{ A: '1', B: 'x' }, { A: '2', B: 'x' }, { A: '', B: ' ' }] };
      expect(evalAggregate('ROW_COUNT(G)', gridAttrs)).toBe(3);
      expect(evalAggregate('SUM(G.A)', gridAttrs)).toBe(3);
      expect(evalAggregate('COUNT_DISTINCT(G.B)', gridAttrs)).toBe(1);
      expect(evalAggregate('AVG(G.A)', gridAttrs)).toBeNull();
    });
  });

  describe('hàm hỗ trợ ô nhập', () => {
    it('firstHeaderFieldError: chỉ xét luật của ô, bỏ UNIQUE và EXPR, bỏ cảnh báo', () => {
      const rules = [
        rule({ fieldKey: 'NAME', ruleKind: 'UNIQUE' }),
        rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', severity: 'WARN' }),
        rule({ fieldKey: 'NAME', ruleKind: 'MIN_LEN', ruleParam: '2' }),
        rule({ fieldKey: 'CODE', ruleKind: 'REQUIRED' }),
      ];
      expect(firstHeaderFieldError('NAME', rules, ctx({ attrs: { NAME: 'a' } }))).toBe('Tên phải có ít nhất 2 ký tự');
      expect(firstHeaderFieldError('NAME', rules, ctx({ attrs: { NAME: 'ab' } }))).toBeNull();
    });

    it('maxLengthOf: lấy MAX_LEN nhỏ nhất, bỏ luật có APPLY_WHEN hoặc mức WARN', () => {
      const rules = [
        rule({ fieldKey: 'CODE', ruleKind: 'MAX_LEN', ruleParam: '20' }),
        rule({ fieldKey: 'CODE', ruleKind: 'MAX_LEN', ruleParam: '10' }),
        rule({ fieldKey: 'CODE', ruleKind: 'MAX_LEN', ruleParam: '5', applyWhen: "X = '1'" }),
        rule({ fieldKey: 'CODE', ruleKind: 'MAX_LEN', ruleParam: '3', severity: 'WARN' }),
      ];
      expect(maxLengthOf('CODE', rules)).toBe(10);
      expect(maxLengthOf('NAME', rules)).toBeNull();
    });

    it('ruleDependencyKeys: ô so sánh và ô trong APPLY_WHEN', () => {
      const keys = ruleDependencyKeys(
        rule({ fieldKey: 'SIGN_DATE', ruleKind: 'COMPARE', compareField: 'DOC_DATE', applyWhen: "CODE = 'A' AND DIRECTION = 'EXPORT'" }),
        new Set(['SIGN_DATE', 'DOC_DATE', 'CODE']),
      );
      expect(keys.sort()).toEqual(['CODE', 'DOC_DATE']);
    });
  });
});

describe('uniqueSelectColumns', () => {
  const cols = [
    { fieldKey: 'MEMBER_NAME', widget: 'SELECT' },
    { fieldKey: 'MEMBER_POSITION', widget: 'LABEL', dependsOn: 'MEMBER_NAME' },
    { fieldKey: 'NOTE', widget: 'INPUT' },
    { fieldKey: 'GOODS_ID', widget: 'SELECT' },
  ];
  const unique = (r: Partial<DocFieldRule> & Pick<DocFieldRule, 'fieldKey'>): DocFieldRule => ({ ruleKind: 'UNIQUE', severity: 'ERROR', ...r });

  it('luật tổ hợp tên + chức vụ (chức vụ do tên quyết định) ⇒ lọc cột tên', () => {
    const rules = [unique({ fieldKey: 'MEMBER_NAME', ruleParam: 'MEMBER_NAME,MEMBER_POSITION', gridKey: 'MEMBERS' })];
    expect([...uniqueSelectColumns(rules, 'MEMBERS', cols)]).toEqual(['MEMBER_NAME']);
  });

  it('recognizes an optional parent when checking a derived column in a composite UNIQUE rule', () => {
    const rules = [unique({ fieldKey: 'MEMBER_NAME', ruleParam: 'MEMBER_NAME,MEMBER_POSITION', gridKey: 'MEMBERS' })];
    const optionalCols = [cols[0], { fieldKey: 'MEMBER_POSITION', widget: 'TEXT', dependsOn: ' MEMBER_NAME? ' }];
    expect([...uniqueSelectColumns(rules, 'MEMBERS', optionalCols)]).toEqual(['MEMBER_NAME']);
  });

  it('luật của lưới khác, mức WARN, cột nhập tay, hoặc tổ hợp với cột độc lập ⇒ không lọc', () => {
    expect(uniqueSelectColumns([unique({ fieldKey: 'MEMBER_NAME', gridKey: 'OTHER' })], 'MEMBERS', cols).size).toBe(0);
    expect(uniqueSelectColumns([unique({ fieldKey: 'MEMBER_NAME', severity: 'WARN' })], 'MEMBERS', cols).size).toBe(0);
    expect(uniqueSelectColumns([unique({ fieldKey: 'NOTE' })], 'MEMBERS', cols).size).toBe(0);
    expect(uniqueSelectColumns([unique({ fieldKey: 'MEMBER_NAME', ruleParam: 'MEMBER_NAME,GOODS_ID' })], 'MEMBERS', cols).size).toBe(0);
  });

  it('luật không khai gridKey nhưng cột thuộc lưới ⇒ vẫn áp; luật khác loại UNIQUE ⇒ bỏ qua', () => {
    expect(uniqueSelectColumns([unique({ fieldKey: 'GOODS_ID' })], 'MEMBERS', cols).has('GOODS_ID')).toBe(true);
    expect(uniqueSelectColumns([{ fieldKey: 'GOODS_ID', ruleKind: 'REQUIRED' }], 'MEMBERS', cols).size).toBe(0);
  });
});

/**
 * Luật chỉ áp dụng khi GỬI DUYỆT (PKNCL E09 / E10): APPLY_WHEN nhắc biến `STEP` (`SAVE` khi Lưu, `SUBMIT` khi gửi duyệt),
 * đối xứng `DocFieldValidationService.validate` / `validateForSubmit` bên BE.
 */
describe('APPLY_WHEN theo biến STEP', () => {
  const SUBMIT_STANDARD = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'";
  const SUBMIT_CONTRACT = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'CONTRACT'";
  const MESSAGES: Record<string, string> = {
    'k.std': 'Nhập Kết quả thực tế (Quy chuẩn)',
    'k.row': 'Nhập đủ Chỉ tiêu, Kết quả, Đánh giá (Hợp đồng)',
    'k.min1': 'Nhập ít nhất 1 chỉ tiêu',
  };
  const COLUMNS = ['CRITERIA_NAME', 'CRITERIA_VALUE', 'CRITERIA_RESULT'];

  /** Ngữ cảnh kiểu PKNCL: ô đầu form `CRITERIA_BASIS`, ba cột dùng chung cho ba lưới CRITERIA / CRITERIA_SENSORY / CRITERIA_TECH. */
  function pkncl(basis: string, step: RuleStep | undefined, gridAttrs: GridRowsByKey, extra: Partial<DocRuleContext> = {}): DocRuleContext {
    return ctx({
      headerKeys: new Set(['CRITERIA_BASIS']),
      gridFieldKeys: new Set(COLUMNS),
      attrs: { CRITERIA_BASIS: basis },
      applyWhenValues: { CRITERIA_BASIS: basis },
      gridAttrs,
      step,
      translateMessage: (key) => MESSAGES[key] ?? null,
      ...extra,
    });
  }

  const standardResult = rule({ fieldKey: 'CRITERIA_VALUE', gridKey: 'CRITERIA', ruleKind: 'REQUIRED', applyWhen: SUBMIT_STANDARD, msgKey: 'k.std' });
  const contractRows = ['CRITERIA_SENSORY', 'CRITERIA_TECH'].flatMap((gridKey) =>
    COLUMNS.map((fieldKey) => rule({ fieldKey, gridKey, ruleKind: 'REQUIRED', applyWhen: SUBMIT_CONTRACT, msgKey: 'k.row' })),
  );
  const contractMinOne = rule({
    fieldKey: 'CRITERIA_BASIS',
    ruleKind: 'EXPR',
    ruleParam: 'ROW_COUNT(CRITERIA_SENSORY) + ROW_COUNT(CRITERIA_TECH) >= 1',
    applyWhen: SUBMIT_CONTRACT,
    msgKey: 'k.min1',
  });
  const messages = (violations: { message: string }[]): string[] => violations.map((v) => v.message);

  it('RULE_STEP: đúng hai giá trị mà BE dùng', () => {
    expect(RULE_STEP).toEqual({ SAVE: 'SAVE', SUBMIT: 'SUBMIT' });
  });

  describe('luật cột lưới có STEP (E09 Quy chuẩn)', () => {
    const rows = { CRITERIA: [{ CRITERIA_VALUE: '' }, { CRITERIA_VALUE: '12' }, { CRITERIA_VALUE: '  ' }] };

    it('Lưu nháp thiếu Kết quả thực tế vẫn qua (bước SAVE, và mặc định khi không truyền bước)', () => {
      expect(validateDocRules([standardResult], pkncl('STANDARD', RULE_STEP.SAVE, rows))).toEqual([]);
      expect(validateDocRules([standardResult], pkncl('STANDARD', undefined, rows))).toEqual([]);
    });

    it('Gửi duyệt thiếu Kết quả thực tế bị chặn từng dòng, đúng câu của MSG_KEY', () => {
      const violations = validateDocRules([standardResult], pkncl('STANDARD', RULE_STEP.SUBMIT, rows));
      expect(messages(violations)).toEqual(['Nhập Kết quả thực tế (Quy chuẩn)', 'Nhập Kết quả thực tế (Quy chuẩn)']);
      expect(violations.every((v) => v.severity === 'ERROR' && v.fieldKey === 'CRITERIA_VALUE')).toBeTrue();
    });

    it('Gửi duyệt đủ Kết quả thì qua', () => {
      const full = { CRITERIA: [{ CRITERIA_VALUE: '1' }, { CRITERIA_VALUE: '2' }] };
      expect(validateDocRules([standardResult], pkncl('STANDARD', RULE_STEP.SUBMIT, full))).toEqual([]);
    });

    it('điều kiện lấy từ ô đầu form: Hợp đồng hoặc phiếu cũ chưa có CRITERIA_BASIS thì luật Quy chuẩn không áp', () => {
      expect(validateDocRules([standardResult], pkncl('CONTRACT', RULE_STEP.SUBMIT, rows))).toEqual([]);
      expect(validateDocRules([standardResult], pkncl('', RULE_STEP.SUBMIT, rows))).toEqual([]);
    });

    it('không có MSG_KEY dịch được thì dùng câu mặc định theo tên ô và vị trí dòng', () => {
      const violations = validateDocRules([standardResult], pkncl('STANDARD', RULE_STEP.SUBMIT, rows, { translateMessage: () => null }));
      expect(violations[0].message).toBe('CRITERIA_VALUE (bảng CRITERIA, dòng 1) không được để trống');
    });
  });

  describe('luật cột lưới có STEP (E10 Hợp đồng)', () => {
    const gridAttrs = {
      CRITERIA_SENSORY: [{ CRITERIA_NAME: 'Màu sắc', CRITERIA_VALUE: '', CRITERIA_RESULT: '' }],
      CRITERIA_TECH: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_VALUE: '13', CRITERIA_RESULT: 'Đạt' }],
    };

    it('Lưu nháp dòng thiếu cột vẫn qua', () => {
      expect(validateDocRules(contractRows, pkncl('CONTRACT', RULE_STEP.SAVE, gridAttrs))).toEqual([]);
    });

    it('Gửi duyệt chặn đúng ô thiếu của đúng lưới, không lẫn sang lưới khác dùng chung khoá cột', () => {
      const violations = validateDocRules(contractRows, pkncl('CONTRACT', RULE_STEP.SUBMIT, gridAttrs));
      expect(violations.map((v) => v.fieldKey)).toEqual(['CRITERIA_VALUE', 'CRITERIA_RESULT']);
      expect(new Set(messages(violations))).toEqual(new Set(['Nhập đủ Chỉ tiêu, Kết quả, Đánh giá (Hợp đồng)']));
    });

    it('Quy chuẩn hoặc phiếu cũ chưa có CRITERIA_BASIS thì luật Hợp đồng không áp', () => {
      expect(validateDocRules(contractRows, pkncl('STANDARD', RULE_STEP.SUBMIT, gridAttrs))).toEqual([]);
      expect(validateDocRules(contractRows, pkncl('', RULE_STEP.SUBMIT, gridAttrs))).toEqual([]);
    });
  });

  describe('luật đầu form có STEP', () => {
    const requiredName = rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "STEP = 'SUBMIT'" });

    it('Lưu nháp không chặn, Gửi duyệt chặn', () => {
      expect(validateDocRules([requiredName], ctx({ step: RULE_STEP.SAVE }))).toEqual([]);
      expect(validateDocRules([requiredName], ctx())).toEqual([]);
      expect(validateDocRules([requiredName], ctx({ step: RULE_STEP.SUBMIT }))).toHaveSize(1);
      expect(validateDocRules([requiredName], ctx({ step: RULE_STEP.SUBMIT, attrs: { NAME: 'A' } }))).toEqual([]);
    });

    it('validator từng ô (firstHeaderFieldError) chạy ở bước SAVE nên không báo luật chỉ áp khi gửi duyệt', () => {
      expect(firstHeaderFieldError('NAME', [requiredName], ctx())).toBeNull();
    });

    it('ô bị ẩn theo VISIBLE_WHEN vẫn không bị kiểm dù đang gửi duyệt', () => {
      expect(validateDocRules([requiredName], ctx({ step: RULE_STEP.SUBMIT, hiddenHeaderKeys: new Set(['NAME']) }))).toEqual([]);
    });

    it('EXPR cộng hai hàm (E10 tối thiểu 1 chỉ tiêu) FE chưa đọc được: FE bỏ qua, chỉ BE chặn khi gửi duyệt', () => {
      expect(validateDocRules([contractMinOne], pkncl('CONTRACT', RULE_STEP.SUBMIT, { CRITERIA_SENSORY: [], CRITERIA_TECH: [] }))).toEqual([]);
    });
  });

  describe('cú pháp APPLY_WHEN giống BE', () => {
    /** Luật REQUIRED trên NAME còn trống: có vi phạm ⇔ luật áp dụng ở bước đó. */
    const applies = (applyWhen: string, step: RuleStep, basis = 'CONTRACT'): boolean =>
      validateDocRules([rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen })], pkncl(basis, step, {})).length === 1;

    const cases: [string, boolean, boolean][] = [
      // biểu thức, áp khi Lưu, áp khi Gửi duyệt
      ["STEP = 'SUBMIT'", false, true],
      ["step = 'SUBMIT'", false, true],
      ["STEP != 'SUBMIT'", true, false],
      ["STEP <> 'SAVE'", false, true],
      ["NOT STEP = 'SUBMIT'", true, false],
      ["STEP IN ('SAVE', 'SUBMIT')", true, true],
      ["STEP NOT IN ('SAVE')", false, true],
      ["STEP = 'SUBMIT' AND CRITERIA_BASIS = 'CONTRACT'", false, true],
      ["STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'", false, false],
      ["STEP = 'SUBMIT' OR CRITERIA_BASIS = 'CONTRACT'", true, true],
      ["(STEP = 'SAVE' OR STEP = 'SUBMIT') AND NOT CRITERIA_BASIS = 'STANDARD'", true, true],
      ["STEP = 'save'", false, false],
    ];
    for (const [expr, onSave, onSubmit] of cases) {
      it(`${expr} ⇒ Lưu: ${onSave}, Gửi duyệt: ${onSubmit}`, () => {
        expect(applies(expr, RULE_STEP.SAVE)).toBe(onSave);
        expect(applies(expr, RULE_STEP.SUBMIT)).toBe(onSubmit);
      });
    }

    it('STEP do nơi gọi truyền luôn thắng ô form cùng tên (client không tự khai STEP để lách)', () => {
      const requiredName = rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "STEP = 'SUBMIT'" });
      const spoofed = ctx({ step: RULE_STEP.SAVE, applyWhenValues: { STEP: 'SUBMIT', step: 'SUBMIT' } });
      expect(validateDocRules([requiredName], spoofed)).toEqual([]);
      const hidden = ctx({ step: RULE_STEP.SUBMIT, applyWhenValues: { STEP: 'SAVE', Step: 'SAVE' } });
      expect(validateDocRules([requiredName], hidden)).toHaveSize(1);
    });

    it('biểu thức có STEP nhưng sai cú pháp: luật vẫn áp dụng (cùng chính sách APPLY_WHEN lỗi của BE)', () => {
      spyOn(console, 'warn');
      expect(applies("STEP = ", RULE_STEP.SAVE)).toBeTrue();
      expect(applies("STEP = 'SUBMIT' AND", RULE_STEP.SAVE)).toBeTrue();
    });
  });

  describe('luật KHÔNG nhắc STEP giữ nguyên hành vi cũ ở cả hai bước', () => {
    const steps = [undefined, RULE_STEP.SAVE, RULE_STEP.SUBMIT];

    it('cột lưới có APPLY_WHEN không STEP vẫn luôn áp dụng (FE theo BE: không chặn nhiều hơn BE)', () => {
      const gridRule = rule({ fieldKey: 'CRITERIA_VALUE', gridKey: 'CRITERIA', ruleKind: 'REQUIRED', applyWhen: "CRITERIA_BASIS = 'STANDARD'" });
      for (const step of steps) {
        for (const basis of ['STANDARD', 'CONTRACT', '']) {
          expect(validateDocRules([gridRule], pkncl(basis, step, { CRITERIA: [{ CRITERIA_VALUE: '' }] }))).toHaveSize(1);
        }
      }
    });

    it('ô đầu form có APPLY_WHEN không STEP vẫn xét điều kiện như trước', () => {
      const headerRule = rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "DIRECTION = 'EXPORT'" });
      for (const step of steps) {
        expect(validateDocRules([headerRule], ctx({ step, applyWhenValues: { DIRECTION: 'IMPORT' } }))).toEqual([]);
        expect(validateDocRules([headerRule], ctx({ step, applyWhenValues: { DIRECTION: 'EXPORT' } }))).toHaveSize(1);
      }
    });

    it('luật không có APPLY_WHEN áp dụng ở mọi bước', () => {
      const plain = rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED' });
      for (const step of steps) {
        expect(validateDocRules([plain], ctx({ step }))).toHaveSize(1);
      }
    });

    it('chữ STEP chỉ nằm trong dấu nháy không phải biến STEP: vẫn xét theo cách cũ', () => {
      const header = rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "CODE = 'STEP'" });
      const grid = rule({ fieldKey: 'QTY', ruleKind: 'REQUIRED', applyWhen: "CODE = 'STEP'" });
      const rows = { GOODS: [{ QTY: '' }] };
      for (const step of steps) {
        expect(ruleMentionsStep(header)).toBeFalse();
        expect(validateDocRules([header], ctx({ step, applyWhenValues: { CODE: 'X' } }))).toEqual([]);
        expect(validateDocRules([header], ctx({ step, applyWhenValues: { CODE: 'STEP' } }))).toHaveSize(1);
        expect(validateDocRules([grid], ctx({ step, gridAttrs: rows, applyWhenValues: { CODE: 'X' } }))).toHaveSize(1);
      }
    });

    it('ruleMentionsStep: chỉ luật có APPLY_WHEN nhắc biến STEP', () => {
      expect(ruleMentionsStep(standardResult)).toBeTrue();
      expect(ruleMentionsStep(contractMinOne)).toBeTrue();
      expect(ruleMentionsStep(rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED' }))).toBeFalse();
      expect(ruleMentionsStep(rule({ fieldKey: 'NAME', ruleKind: 'REQUIRED', applyWhen: "DIRECTION = 'EXPORT'" }))).toBeFalse();
    });
  });
});
