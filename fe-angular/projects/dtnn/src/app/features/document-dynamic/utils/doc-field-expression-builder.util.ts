export type VisualConditionOperator = '=' | '!=' | 'IN' | 'NOT IN';
export type VisualConditionCombinator = 'AND' | 'OR';

export interface VisualCondition {
  fieldKey: string;
  operator: VisualConditionOperator;
  values: string[];
}

export interface VisualConditionGroup {
  combinator: VisualConditionCombinator;
  conditions: VisualCondition[];
}

const NUMBER_RE = /^-?\d+(?:\.\d+)?$/;
// Match only the header; a greedy whitespace/value pair with an end anchor can backtrack quadratically.
const CONDITION_RE = /^([A-Z_]\w*)\s*(NOT\s+IN|IN|!=|<>|=)/i;

/**
 * Đọc phần biểu thức phẳng mà Visual Builder biểu diễn được. Biểu thức có ngoặc lồng hoặc trộn AND/OR
 * trả null để dialog tự chuyển sang chế độ nâng cao và giữ nguyên chuỗi người dùng đã cấu hình.
 */
export function parseVisualConditionExpression(expr: string | null | undefined): VisualConditionGroup | null {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return { combinator: 'AND', conditions: [] };
  }
  const split = splitTopLevelConditions(normalized);
  if (!split || new Set(split.combinators).size > 1) {
    return null;
  }
  const conditions: VisualCondition[] = [];
  for (const part of split.parts) {
    const condition = parseCondition(part);
    if (!condition) {
      return null;
    }
    conditions.push(condition);
  }
  return { combinator: split.combinators[0] ?? 'AND', conditions };
}

/** Visual Rule Builder → cú pháp chuỗi đang được runtime/backend lưu trong VISIBLE_WHEN/READONLY_WHEN. */
export function serializeVisualConditionGroup(group: VisualConditionGroup): string {
  return group.conditions
    .map((condition) => {
      const values = condition.values.map(serializeLiteral);
      if (condition.operator === 'IN' || condition.operator === 'NOT IN') {
        return `${condition.fieldKey} ${condition.operator} (${values.join(', ')})`;
      }
      return `${condition.fieldKey} ${condition.operator} ${values[0] ?? "''"}`;
    })
    .join(` ${group.combinator} `);
}

function parseCondition(part: string): VisualCondition | null {
  const normalized = part.trim();
  const match = CONDITION_RE.exec(normalized);
  if (!match) {
    return null;
  }
  const operator = match[2].replace(/\s+/g, ' ').toUpperCase().replace('<>', '!=') as VisualConditionOperator;
  const rawValue = normalized.slice(match[0].length).trim();
  if (!rawValue || /[\r\n\u2028\u2029]/.test(rawValue)) {
    return null;
  }
  const tokens = operator === 'IN' || operator === 'NOT IN'
    ? parseList(rawValue)
    : [parseLiteral(rawValue)];
  if (tokens.includes(null)) {
    return null;
  }
  return { fieldKey: match[1], operator, values: tokens as string[] };
}

function parseList(value: string): Array<string | null> {
  if (!(value.startsWith('(') && value.endsWith(')'))) {
    return [null];
  }
  const content = value.slice(1, -1);
  const parts = splitCommaSeparated(content);
  return parts.length ? parts.map(parseLiteral) : [null];
}

function parseLiteral(value: string): string | null {
  const normalized = value.trim();
  if (NUMBER_RE.test(normalized)) {
    return normalized;
  }
  if (normalized.startsWith("'") && normalized.endsWith("'")) {
    const inner = normalized.slice(1, -1);
    if (/^(?:[^']|'')*$/.test(inner)) {
      return inner.replaceAll("''", "'");
    }
  }
  return null;
}

function serializeLiteral(value: string): string {
  const normalized = String(value ?? '').trim();
  return NUMBER_RE.test(normalized) ? normalized : `'${normalized.replaceAll("'", "''")}'`;
}

interface ConditionScanState {
  depth: number;
  quoted: boolean;
}

function advanceConditionScan(expr: string, index: number, state: ConditionScanState): number {
  const char = expr[index];
  if (char === "'") {
    if (state.quoted && expr[index + 1] === "'") {
      return index + 1;
    }
    state.quoted = !state.quoted;
  } else if (!state.quoted) {
    if (char === '(') {
      state.depth++;
    } else if (char === ')') {
      state.depth--;
    }
  }
  return index;
}

function splitTopLevelConditions(expr: string): {
  parts: string[];
  combinators: VisualConditionCombinator[];
} | null {
  const parts: string[] = [];
  const combinators: VisualConditionCombinator[] = [];
  let start = 0;
  const state: ConditionScanState = { depth: 0, quoted: false };
  let i = 0;
  while (i < expr.length) {
    i = advanceConditionScan(expr, i, state);
    if (state.depth < 0) {
      return null;
    }
    const connector = state.quoted || state.depth !== 0 ? null : connectorAt(expr, i);
    if (!connector) {
      i++;
      continue;
    }
    parts.push(expr.slice(start, i).trim());
    combinators.push(connector);
    i += connector.length;
    start = i;
  }
  if (state.quoted || state.depth !== 0) {
    return null;
  }
  parts.push(expr.slice(start).trim());
  return parts.every(Boolean) ? { parts, combinators } : null;
}

function connectorAt(expr: string, index: number): VisualConditionCombinator | null {
  for (const word of ['AND', 'OR'] as const) {
    if (expr.slice(index, index + word.length).toUpperCase() !== word) {
      continue;
    }
    const before = expr[index - 1];
    const after = expr[index + word.length];
    if ((!before || /\s/.test(before)) && (!after || /\s/.test(after))) {
      return word;
    }
  }
  return null;
}

function splitCommaSeparated(value: string): string[] {
  const parts: string[] = [];
  let start = 0;
  let quoted = false;
  for (let i = 0; i < value.length; i++) {
    if (value[i] === "'") {
      if (quoted && value[i + 1] === "'") {
        i++;
      } else {
        quoted = !quoted;
      }
    } else if (value[i] === ',' && !quoted) {
      parts.push(value.slice(start, i).trim());
      start = i + 1;
    }
  }
  parts.push(value.slice(start).trim());
  return parts.filter(Boolean);
}
