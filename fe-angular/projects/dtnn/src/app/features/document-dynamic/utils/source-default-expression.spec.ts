import { evaluateDefaultExpr, isSourceDefaultExpr, soleChoice, validateDefaultExpression } from './document-field-dependency.util';

describe('SOURCE_VALUE default expression', () => {
  it('accepts its explicit signature and defers evaluation to the configured source', () => {
    expect(isSourceDefaultExpr(' source_value ( ) ')).toBeTrue();
    expect(validateDefaultExpression('SOURCE_VALUE()')).toBeNull();
    expect(evaluateDefaultExpr('SOURCE_VALUE()', {}, {})).toBeUndefined();
  });

  it('rejects arguments and incomplete function syntax', () => {
    expect(isSourceDefaultExpr('SOURCE_VALUE(USERNAME)')).toBeFalse();
    expect(validateDefaultExpression('SOURCE_VALUE(USERNAME)')).not.toBeNull();
    expect(validateDefaultExpression('SOURCE_VALUE(')).not.toBeNull();
  });
});

describe('soleChoice', () => {
  type Opt = { value: string; selectable?: boolean | null };
  const site: Opt = { value: '10', selectable: false };
  const store: Opt = { value: '11', selectable: true };

  const sourceTree = { widget: 'treeselect', defaultExpr: 'SOURCE_VALUE()' };

  it('ô cây SOURCE_VALUE(): bỏ nút nhóm (SELECTABLE 0) trước khi đếm', () => {
    expect(soleChoice(sourceTree, [site, store])).toBe(store);
    expect(soleChoice<Opt>(sourceTree, [site, store, { value: '12' }])).toBeNull();
  });

  it('ô cây không khai SOURCE_VALUE() và ô thường giữ cách đếm cũ: đúng 1 dòng', () => {
    expect(soleChoice({ widget: 'TREESELECT' }, [site, store])).toBeNull();
    expect(soleChoice({ widget: 'SELECT', defaultExpr: 'SOURCE_VALUE()' }, [site, store])).toBeNull();
    expect(soleChoice({ widget: 'SELECT' }, [site])).toBe(site);
    expect(soleChoice({ widget: 'SELECT' }, [])).toBeNull();
  });
});
