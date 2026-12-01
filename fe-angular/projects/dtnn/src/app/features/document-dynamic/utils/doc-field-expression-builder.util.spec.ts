import {
  parseVisualConditionExpression,
  serializeVisualConditionGroup,
} from './doc-field-expression-builder.util';

describe('doc-field-expression-builder', () => {
  it('keeps connectors inside escaped string literals', () => {
    expect(parseVisualConditionExpression("NAME = 'A AND O''HARE' OR STATE = 'B'")).toEqual({
      combinator: 'OR',
      conditions: [
        { fieldKey: 'NAME', operator: '=', values: ["A AND O'HARE"] },
        { fieldKey: 'STATE', operator: '=', values: ['B'] },
      ],
    });
  });

  it('rejects incomplete and unbalanced expressions', () => {
    for (const expression of ["A = ", "A = 'x", "A = 'x')", "(A = 'x'", "A = 'x' AND", "A = 'x\ny'"]) {
      expect(parseVisualConditionExpression(expression)).withContext(expression).toBeNull();
    }
    expect(parseVisualConditionExpression('A = ' + ' '.repeat(20000))).toBeNull();
  });
  it('parses a flat AND expression', () => {
    expect(parseVisualConditionExpression("GOODS_CLASS = 'VT' AND METHOD != 'NHAP'"))
      .toEqual({
        combinator: 'AND',
        conditions: [
          { fieldKey: 'GOODS_CLASS', operator: '=', values: ['VT'] },
          { fieldKey: 'METHOD', operator: '!=', values: ['NHAP'] },
        ],
      });
  });

  it('parses IN and escaped quotes', () => {
    expect(parseVisualConditionExpression("STATUS NOT IN ('A', 'O''HARE', 3)"))
      .toEqual({
        combinator: 'AND',
        conditions: [{ fieldKey: 'STATUS', operator: 'NOT IN', values: ['A', "O'HARE", '3'] }],
      });
  });

  it('advances past escaped quotes and connectors without skipping the next condition', () => {
    const expression = "NAME IN ('O''HARE', 'AND OR', '()') AND STATUS = 'A' AND COUNT = 12";
    const parsed = parseVisualConditionExpression(expression);
    expect(parsed?.conditions).toEqual([
      { fieldKey: 'NAME', operator: 'IN', values: ["O'HARE", 'AND OR', '()'] },
      { fieldKey: 'STATUS', operator: '=', values: ['A'] },
      { fieldKey: 'COUNT', operator: '=', values: ['12'] },
    ]);
    expect(parsed && serializeVisualConditionGroup(parsed)).toBe(expression);
  });

  it('falls back to raw mode for nested or mixed expressions', () => {
    expect(parseVisualConditionExpression("(A = '1' OR B = '2') AND C = '3'")).toBeNull();
    expect(parseVisualConditionExpression("A = '1' OR B = '2' AND C = '3'")).toBeNull();
  });

  it('serializes values safely', () => {
    expect(serializeVisualConditionGroup({
      combinator: 'OR',
      conditions: [
        { fieldKey: 'GOODS_CLASS', operator: 'IN', values: ['VT', 'LTM'] },
        { fieldKey: 'NAME', operator: '=', values: ["O'HARE"] },
      ],
    })).toBe("GOODS_CLASS IN ('VT', 'LTM') OR NAME = 'O''HARE'");
  });
});
