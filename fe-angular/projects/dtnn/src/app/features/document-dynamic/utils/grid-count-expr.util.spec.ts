import { evaluateGridCount, isGridCountExpr } from './grid-count-expr.util';
import { evaluateDefaultExpr, isAggregateDefaultExpr, validateDefaultExpression } from './document-field-dependency.util';

/** Dữ liệu như Phiếu kiểm tra chất lượng: lưới Quy chuẩn (nguồn SQL) + 2 lưới nhập tay theo Hợp đồng. */
const grids = {
  CRITERIA: [{ QUALITY_CRITERIA_ID: '11', CRITERIA_RESULT: '0' }, { QUALITY_CRITERIA_ID: '12', CRITERIA_RESULT: '' }],
  CRITERIA_SENSORY: [{ CRITERIA_NAME: 'Màu sắc', CRITERIA_RESULT: '0' }, {}],
  CRITERIA_TECH: [
    { CRITERIA_NAME: 'Độ ẩm', CRITERIA_RESULT: '1' },
    { CRITERIA_VALUE: '13,5' },
    { CRITERIA_NAME: ' ', CRITERIA_RESULT: null },
  ],
};
const contractOnly = (key: string) => key !== 'CRITERIA';
const ALL = 'CRITERIA|CRITERIA_SENSORY|CRITERIA_TECH';
const SUMMARY =
  `TEXT('Tổng số chỉ tiêu: {COUNT_FILLED(${ALL}.QUALITY_CRITERIA_ID|CRITERIA_NAME|CRITERIA_VALUE|CRITERIA_RESULT)}` +
  ` · Đạt: {COUNT_IF(${ALL}.CRITERIA_RESULT, 0)} · Không đạt: {COUNT_IF(${ALL}.CRITERIA_RESULT, 1)}')`;

describe('grid-count-expr.util', () => {
  it('COUNT_IF gộp nhiều lưới, nhận nhiều giá trị (chữ trần hoặc chuỗi trong nháy)', () => {
    expect(evaluateGridCount('COUNT_IF(CRITERIA_SENSORY|CRITERIA_TECH.CRITERIA_RESULT, 0)', grids)).toBe(1);
    expect(evaluateGridCount("COUNT_IF(CRITERIA_SENSORY | CRITERIA_TECH.CRITERIA_RESULT, '0', 1)", grids)).toBe(2);
    expect(evaluateGridCount("count_if(criteria_tech.criteria_value, '13,5')", grids)).toBe(1);
  });

  it('COUNT_FILLED bỏ dòng mà mọi cột liệt kê đều trống (kể cả chỉ có khoảng trắng / null)', () => {
    expect(evaluateGridCount('COUNT_FILLED(CRITERIA_SENSORY|CRITERIA_TECH.CRITERIA_NAME|CRITERIA_VALUE|CRITERIA_RESULT)', grids)).toBe(3);
    expect(evaluateGridCount('COUNT_FILLED(CRITERIA_TECH.CRITERIA_NAME)', grids)).toBe(1);
  });

  it('chỉ đếm lưới đang hiện; lưới không có trong dữ liệu tính là 0 dòng', () => {
    expect(evaluateGridCount(`COUNT_IF(${ALL}.CRITERIA_RESULT, 0)`, grids)).toBe(2);
    expect(evaluateGridCount(`COUNT_IF(${ALL}.CRITERIA_RESULT, 0)`, grids, contractOnly)).toBe(1);
    expect(evaluateGridCount('COUNT_FILLED(KHONG_CO.F)', grids)).toBe(0);
  });

  it('nhận diện đúng cú pháp; sai cú pháp trả undefined', () => {
    expect(isGridCountExpr('COUNT_IF(G.F, 1)')).toBeTrue();
    expect(isGridCountExpr('COUNT_FILLED(G1|G2.A|B)')).toBeTrue();
    expect(isGridCountExpr('COUNT_IF(G.F)')).toBeFalse();
    expect(isGridCountExpr('COUNT_FILLED(G)')).toBeFalse();
    expect(evaluateGridCount('ROW_COUNT(G)', grids)).toBeUndefined();
  });
});

describe('DEFAULT_EXPR TEXT + COUNT_IF/COUNT_FILLED (thanh tổng hợp khai bằng cấu hình)', () => {
  it('Hợp đồng: chỉ đếm 2 lưới nhập tay, bỏ dòng trống', () => {
    expect(evaluateDefaultExpr(SUMMARY, {}, grids, contractOnly)).toBe('Tổng số chỉ tiêu: 3 · Đạt: 1 · Không đạt: 1');
  });

  it('Quy chuẩn: chỉ đếm lưới CRITERIA, dòng chưa đánh giá vẫn tính vào tổng', () => {
    expect(evaluateDefaultExpr(SUMMARY, {}, grids, (key) => key === 'CRITERIA')).toBe(
      'Tổng số chỉ tiêu: 2 · Đạt: 1 · Không đạt: 0',
    );
  });

  it("TEXT ghép FIELD_KEY, ROW_COUNT; '' là một dấu nháy; ô chưa có giá trị thành rỗng", () => {
    expect(evaluateDefaultExpr("TEXT('Phiếu {DOC_NO} có {ROW_COUNT(CRITERIA)} dòng ''QC''{EMPTY}')", { DOC_NO: 'P1' }, grids)).toBe(
      "Phiếu P1 có 2 dòng 'QC'",
    );
  });

  it('được tính lại khi lưới đổi như các biểu thức tổng hợp khác', () => {
    expect(isAggregateDefaultExpr(SUMMARY)).toBeTrue();
    expect(isAggregateDefaultExpr('COUNT_IF(G.F, 1)')).toBeTrue();
    expect(isAggregateDefaultExpr('COUNT_FILLED(G.F)')).toBeTrue();
  });

  it('màn cấu hình: nhận biểu thức đúng, báo lỗi phần {…} sai hoặc không tính được ở giao diện', () => {
    expect(validateDefaultExpression(SUMMARY)).toBeNull();
    expect(validateDefaultExpression('COUNT_IF(G1|G2.F, 0, 1)')).toBeNull();
    expect(validateDefaultExpression('COUNT_FILLED(G.A|B)')).toBeNull();
    expect(validateDefaultExpression("TEXT('không có biểu thức')")).toContain('ít nhất một');
    expect(validateDefaultExpression("TEXT('{SUM(G)}')")).toContain('SUM cần dạng');
    expect(validateDefaultExpression("TEXT('{FIRST_ROW(G.F)}')")).toContain('không nhận');
    expect(validateDefaultExpression("TEXT('{SOURCE_VALUE()}')")).toContain('không nhận');
  });
});
