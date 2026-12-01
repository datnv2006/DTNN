// Sửa cấu hình Phiếu kiểm nghiệm chất lượng (PKNCL) theo lô bug DTNN_2026_PM-743..775 (29/10/2026).
//
//   node fix_pkncl_261029.js --output <backup.json>            # chỉ lập kế hoạch (rollback, không ghi)
//   node fix_pkncl_261029.js --apply --output <backup.json>    # sao lưu dòng cũ rồi ghi, đọc lại trước commit
//   node fix_pkncl_261029.js --restore <backup.json>           # trả lại đúng ảnh dòng cũ, xoá luật đã thêm
//
// Kết nối: DB_USER (mặc định dtnn_business), DB_PASSWORD (bắt buộc), DB_DSN (mặc định 10.15.24.105:1521/orcl).
// Cần gói `oracledb` (thin mode): npm i oracledb@6.
const fs = require('fs');
const oracledb = require('oracledb');

oracledb.fetchAsString = [oracledb.CLOB];

const DOC_TYPE_CODE = 'PKNCL';
const BY = 'fix-pkncl-261029';
const REQUIRED_MSG = 'Vui lòng nhập: {0}';

/** Số → chuỗi không mất số 0 trước dấu thập phân, bỏ số 0 thừa: 0.5 → "0.5", 14 → "14". */
const num = (x) => `RTRIM(TO_CHAR(${x},'FM999999999990.999999999','NLS_NUMERIC_CHARACTERS=''.,'''),'.')`;

const CRITERIA_SQL =
  'SELECT i.ITEM_ID QUALITY_CRITERIA_ID,i.SECTION_TITLE CRITERIA_GROUP,i.UOM,NVL(i.REQUIREMENT,i.SPEC_VALUE) CRITERIA_REQUIREMENT,' +
  `NVL(i.CONDITION,CASE NVL(i.RULE_TYPE,'ENUM') WHEN 'MIN' THEN '≥ '||${num('i.RULE_MIN')} WHEN 'MAX' THEN '≤ '||${num('i.RULE_MAX')} ` +
  `WHEN 'RANGE' THEN ${num('i.RULE_MIN')}||' - '||${num('i.RULE_MAX')} WHEN 'PM' THEN ${num('i.RULE_BASE')}||' ± '||${num('i.RULE_TOL')} ` +
  "WHEN 'ENUM' THEN 'Đạt' END) CRITERIA_PASS_CONDITION," +
  "CASE WHEN LOWER(COMPOSE(NVL(i.TEST_METHOD,i.SECTION_TITLE))) LIKE '%cảm quan%' THEN 'Cảm quan' ELSE 'Theo '||:APPLIED_STANDARD END TEST_METHOD," +
  '0 PKNCL_ROW_DONE,0 PKNCL_ROW_FAILED FROM QUALITY_CRITERIA_ITEM i JOIN QUALITY_CRITERIA_SET s ON s.CRITERIA_SET_ID=i.CRITERIA_SET_ID ' +
  'LEFT JOIN REGULATION_TYPES r ON r.REGULATION_TYPE_ID=s.REGULATION_TYPE_ID ' +
  "WHERE i.CRITERIA_SET_ID=:CRITERIA_SET_ID AND :CRITERIA_BASIS='STANDARD' ORDER BY i.ITEM_ID";

/** Tồn của lô (cùng nguồn với Tên hàng); lô không có hàng vẫn trả 0 để báo "phải lớn hơn 0" (PM-756). */
const STOCK_SQL =
  "SELECT TO_CHAR(NVL(SUM(s.Q),0)) VALUE,RTRIM(TO_CHAR(NVL(SUM(s.Q),0),'FM999G999G999G990D999','NLS_NUMERIC_CHARACTERS='',.'''),',') LABEL FROM " +
  "(SELECT l.GOODS_ID,NVL(l.IN_QTY,0)-NVL(l.OUT_QTY,0) Q,c.WAREHOUSE_ID W FROM STOCK_LEDGER l JOIN STOCK_CARD c ON c.STOCK_CARD_ID=l.STOCK_CARD_ID " +
  "WHERE c.CARD_TYPE='STOCK_CARD' AND c.STATUS=1 UNION ALL SELECT b.GOODS_ID,NVL(i.OPENING_QTY,0),b.WAREHOUSE_ID FROM STOCK_INVENTORY_DETAIL i " +
  'JOIN STOCK_INVENTORY b ON b.STOCK_INVENTORY_ID=i.STOCK_INVENTORY_ID) s JOIN GOODS g ON g.GOODS_ID=s.GOODS_ID ' +
  'WHERE s.W=TO_NUMBER(:LOT_ID) AND g.STATUS=1 AND (:GOODS_NAME IS NULL OR g.GOODS_NAME=:GOODS_NAME) HAVING TO_NUMBER(:LOT_ID) IS NOT NULL';

/** Giá trị TT-PPBQ gán cho Tên hàng (GOODS_ATTRIBUTE_ASSIGN); không có ⇒ mọi Phương pháp bảo quản (PM-746). */
const STORAGE_METHOD_SQL =
  'SELECT VALUE,LABEL FROM (SELECT v.VALUE_CODE VALUE,v.VALUE_LABEL LABEL,v.SORT_ORDER O,' +
  'CASE WHEN EXISTS(SELECT 1 FROM GOODS_ATTRIBUTE_ASSIGN x JOIN GOODS g ON g.GOODS_ID=x.GOODS_ID WHERE x.ATTRIBUTE_ID=a.ATTRIBUTE_ID ' +
  'AND x.VALUE_ID=v.VALUE_ID AND NVL(x.STATUS,1)=1 AND g.GOODS_NAME=:GOODS_NAME) THEN 0 ELSE 1 END P,' +
  'MIN(CASE WHEN EXISTS(SELECT 1 FROM GOODS_ATTRIBUTE_ASSIGN x JOIN GOODS g ON g.GOODS_ID=x.GOODS_ID WHERE x.ATTRIBUTE_ID=a.ATTRIBUTE_ID ' +
  'AND x.VALUE_ID=v.VALUE_ID AND NVL(x.STATUS,1)=1 AND g.GOODS_NAME=:GOODS_NAME) THEN 0 ELSE 1 END) OVER () BEST ' +
  "FROM GOODS_ATTRIBUTE a JOIN GOODS_ATTRIBUTE_VALUE v ON v.ATTRIBUTE_ID=a.ATTRIBUTE_ID AND v.STATUS=1 WHERE a.STATUS=1 AND a.ATTRIBUTE_CODE='TT-PPBQ') " +
  'WHERE P=BEST ORDER BY O NULLS LAST,LABEL';

/** Ngày lập của Biên bản lấy mẫu đã chọn (PM-775). */
const SAMPLING_DATE_SQL =
  "SELECT VALUE,LABEL FROM (SELECT TO_CHAR(D,'YYYY-MM-DD') VALUE,TO_CHAR(D,'DD/MM/YYYY') LABEL FROM (SELECT NVL(h.DOC_DATE,CASE WHEN " +
  "REGEXP_LIKE(d.VALUE,'^[0-9]{4}-[0-9]{2}-[0-9]{2}') THEN TO_DATE(SUBSTR(d.VALUE,1,10),'YYYY-MM-DD') END) D,h.DOC_HEADER_ID I FROM DOC_HEADER h " +
  "LEFT JOIN DOC_ATTR d ON d.DOC_HEADER_ID=h.DOC_HEADER_ID AND d.FIELD_KEY='DOC_DATE' WHERE h.DOC_TYPE_CODE='BBLM' AND h.STATUS=1 " +
  'AND h.DOC_NO=:SAMPLING_MINUTES_NO) WHERE D IS NOT NULL ORDER BY I DESC) WHERE ROWNUM=1';

const CONCLUSION_SQL = "SELECT '0' VALUE,'Đạt chỉ tiêu' LABEL FROM DUAL UNION ALL SELECT '1','Không đạt chỉ tiêu' FROM DUAL";
const BASIS_SQL = "SELECT 'STANDARD' VALUE,'Quy chuẩn' LABEL FROM DUAL UNION ALL SELECT 'CONTRACT','Hợp đồng' FROM DUAL";

/** Cột DOC_TYPE_FIELD cần đổi theo FIELD_KEY (đầu form, GRID_KEY NULL). */
const FIELD_CHANGES = {
  // PM-769: luôn Quy chuẩn, khoá; ô tự động nên không có ×/mũi tên
  CRITERIA_BASIS: { WIDGET: 'LABEL', SOURCE_KIND: 'SQL', SOURCE_REF: BASIS_SQL, DEFAULT_EXPR: "'STANDARD'", READONLY_WHEN: 'ALWAYS' },
  APPLIED_STANDARD: { PLACEHOLDER: 'Tự điền theo Biên bản lấy mẫu' },
  // PM-744: chỉ một ô Kết luận, chỉ đọc, giá trị CONC_OF_IND
  RESULT: { VISIBLE_WHEN: 'FALSE' },
  CONCLUSION: {
    WIDGET: 'LABEL', SOURCE_KIND: 'SQL', SOURCE_REF: CONCLUSION_SQL, READONLY_WHEN: 'ALWAYS',
    PLACEHOLDER: 'Tự động theo kết quả chỉ tiêu',
  },
  // PM-756: tồn của lô, tự điền, khoá
  STORED_QTY: {
    WIDGET: 'LABEL', SOURCE_KIND: 'SQL', SOURCE_REF: STOCK_SQL, DEPENDS_ON: 'LOT_ID,GOODS_NAME', DEFAULT_EXPR: 'SOURCE_VALUE()',
    READONLY_WHEN: 'ALWAYS', PLACEHOLDER: 'Tự động theo lô đã chọn',
  },
  // PM-746
  STORAGE_METHOD: { SOURCE_REF: STORAGE_METHOD_SQL, PLACEHOLDER: '-- Chọn --' },
  // PM-775: theo Biên bản lấy mẫu, khoá
  // PM-778: ô tự động (LABEL) để nạp lại cả khi Sửa; SOURCE_VALUE() chỉ điền khi lập mới
  SAMPLING_DATE: {
    WIDGET: 'LABEL', SOURCE_KIND: 'SQL', SOURCE_REF: SAMPLING_DATE_SQL, DEPENDS_ON: 'SAMPLING_MINUTES_NO', DEFAULT_EXPR: null,
    READONLY_WHEN: 'ALWAYS', SORT_ORDER: 71,
  },
  QUALITY_LOCATION_ID: { READONLY_WHEN: "SAMPLING_MINUTES_NO != ''" },
  DECISION_NO: { READONLY_WHEN: "SAMPLING_MINUTES_NO != ''" },
  // PM-773: ô Ngày lập phiếu hiện, mặc định hôm nay
  DOC_DATE: {
    WIDGET: 'DATE', LABEL: 'Ngày lập phiếu', SOURCE_KIND: null, SOURCE_REF: null, DEPENDS_ON: null, VISIBLE_WHEN: null,
    READONLY_WHEN: null, DEFAULT_EXPR: 'TODAY', CLEAR_ON_PARENT_CHANGE: 0, SORT_ORDER: 72,
  },
  LAB_TEST_DATE: { SORT_ORDER: 73 },
  // PM-774: số cấp khi Lưu lần đầu
  DOC_NO: { PLACEHOLDER: 'Tự sinh khi Lưu' },
};

/** Luật đổi MSG_KEY / bật tắt, khoá theo (FIELD_KEY, RULE_KIND, RULE_PARAM|null) của luật đang bật. */
const RULE_CHANGES = [
  // Câu báo bắt buộc theo md: "⚠ Vui lòng nhập: <tên trường>" (⚠ do giao diện thêm) — PM-743
  { match: { RULE_KIND: 'REQUIRED', MSG_KEY: 'validation.required', STATUS: 1, GRID_KEY: null }, set: { MSG_KEY: REQUIRED_MSG } },
  { match: { FIELD_KEY: 'LOT_FULL_DATE', RULE_KIND: 'REQUIRED', STATUS: 1 }, set: { MSG_KEY: REQUIRED_MSG } },
  // PM-756
  { match: { FIELD_KEY: 'STORED_QTY', RULE_KIND: 'REGEX', STATUS: 1 }, set: { MSG_KEY: 'Số lượng bảo quản phải lớn hơn 0.' } },
  // PM-775: ngày lấy mẫu theo biên bản, không giới hạn lùi 1 ngày
  { match: { FIELD_KEY: 'SAMPLING_DATE', RULE_KIND: 'MIN', STATUS: 1 }, set: { STATUS: 0 } },
  // PM-773
  { match: { FIELD_KEY: 'DOC_DATE', RULE_KIND: 'MAX', STATUS: 1 }, set: { MSG_KEY: 'Ngày lập phiếu không được lớn hơn ngày hiện tại.' } },
];

/** Luật thêm mới (chưa có thì thêm, có rồi thì bỏ qua). */
const RULE_INSERTS = [
  { FIELD_KEY: 'SAMPLING_MINUTES_NO', RULE_KIND: 'REQUIRED', MSG_KEY: REQUIRED_MSG, SORT_ORDER: 1 },
  { FIELD_KEY: 'CRITERIA_BASIS', RULE_KIND: 'REQUIRED', MSG_KEY: REQUIRED_MSG, SORT_ORDER: 1 },
  { FIELD_KEY: 'DOC_DATE', RULE_KIND: 'REQUIRED', MSG_KEY: REQUIRED_MSG, SORT_ORDER: 1 },
  { FIELD_KEY: 'DOC_DATE', RULE_KIND: 'MIN', RULE_PARAM: 'TODAY-1', MSG_KEY: 'Ngày lập phiếu chỉ được chọn hôm nay hoặc hôm qua.', SORT_ORDER: 3 },
  {
    FIELD_KEY: 'LAB_TEST_DATE', RULE_KIND: 'COMPARE', COMPARE_OP: '>=', COMPARE_FIELD: 'SAMPLING_DATE', SORT_ORDER: 2,
    MSG_KEY: 'Ngày kiểm nghiệm mẫu không được nhỏ hơn Ngày lấy mẫu.',
  },
  {
    FIELD_KEY: 'LAB_TEST_DATE', RULE_KIND: 'COMPARE', COMPARE_OP: '<=', COMPARE_FIELD: 'DOC_DATE', SORT_ORDER: 3,
    MSG_KEY: 'Ngày kiểm nghiệm mẫu không được lớn hơn Ngày lập phiếu.',
  },
];

// ── PM-778: chọn "Theo Biên bản lấy mẫu số" ⇒ tự điền + khoá Địa điểm bảo quản, Tên hàng, QCVN/TCVN, Ngày lấy mẫu, Số QĐ ──
const minutesAttr = (expr) =>
  `SELECT ${expr} VALUE,${expr} LABEL FROM DOC_HEADER h JOIN DOC_ATTR a ON a.DOC_HEADER_ID=h.DOC_HEADER_ID ` +
  "WHERE h.DOC_TYPE_CODE='BBLM' AND h.STATUS=1 AND h.DOC_NO=:SAMPLING_MINUTES_NO";

/** Từ điển trường cho 2 ô ẩn mới (FE chép sang QUALITY_LOCATION_ID / DECISION_NO — LAB_SAMPLING_MINUTES_COPY). */
const FIELD_KEY_INSERTS = [
  { FIELD_KEY: 'SAMPLING_MINUTES_LOCATION_ID', LABEL_VI: 'Nút kho vị trí lấy mẫu (theo Biên bản lấy mẫu)' },
  { FIELD_KEY: 'SAMPLING_MINUTES_DECISION_NO', LABEL_VI: 'Số quyết định (theo Biên bản lấy mẫu)' },
];

const FIELD_INSERTS = [
  {
    FIELD_KEY: 'SAMPLING_MINUTES_LOCATION_ID', LABEL: 'Nút kho vị trí lấy mẫu', SORT_ORDER: 37,
    // Nút sâu nhất đã lưu trên biên bản: Lô → Ngăn → Nhà kho → Điểm kho
    SOURCE_REF:
      'SELECT VALUE,LABEL FROM (' +
      minutesAttr("COALESCE(MAX(DECODE(a.FIELD_KEY,'LOT_ID',a.VALUE)),MAX(DECODE(a.FIELD_KEY,'COMPARTMENT_ID',a.VALUE))," +
        "MAX(DECODE(a.FIELD_KEY,'STOREHOUSE_ID',a.VALUE)),MAX(DECODE(a.FIELD_KEY,'WAREHOUSE_ID',a.VALUE)))") +
      ') WHERE VALUE IS NOT NULL',
  },
  {
    FIELD_KEY: 'SAMPLING_MINUTES_DECISION_NO', LABEL: 'Số quyết định theo biên bản', SORT_ORDER: 38,
    SOURCE_REF: 'SELECT VALUE,LABEL FROM (' + minutesAttr("MAX(DECODE(a.FIELD_KEY,'DECISION_NO',a.VALUE))") + ') WHERE VALUE IS NOT NULL',
  },
];

/**
 * SQL nguồn hiện có được bọc để ƯU TIÊN giá trị của Biên bản lấy mẫu; đã bọc (có :SAMPLING_MINUTES_NO) thì giữ nguyên.
 * Trả thêm DEPENDS_ON để ô nạp lại khi đổi biên bản.
 */
const FIELD_WRAPS = {
  GOODS_NAME: (old) => ({
    SOURCE_REF:
      'SELECT VALUE,LABEL FROM (' + minutesAttr("TO_CHAR(MAX(DECODE(a.FIELD_KEY,'GOODS_NAME',a.VALUE)))") + ') WHERE VALUE IS NOT NULL ' +
      `UNION ALL SELECT VALUE,LABEL FROM (${old}) WHERE :SAMPLING_MINUTES_NO IS NULL`,
    DEPENDS_ON: 'LOT_ID,GOODS_GROUP,SAMPLING_MINUTES_NO',
  }),
  APPLIED_STANDARD: (old) => ({
    SOURCE_REF:
      'SELECT VALUE,LABEL FROM (SELECT VALUE,LABEL FROM (SELECT VALUE,LABEL,0 P FROM (' +
      minutesAttr("TO_CHAR(MAX(DECODE(a.FIELD_KEY,'APPLIED_STANDARD',a.VALUE)))") +
      `) WHERE VALUE IS NOT NULL UNION ALL SELECT VALUE,LABEL,1 FROM (${old})) ORDER BY P) WHERE ROWNUM=1`,
    DEPENDS_ON: 'GOODS_NAME,SAMPLING_MINUTES_NO',
  }),
};

/** PM-770: bỏ cột Số hợp đồng, Khối lượng khai báo, Khối lượng thực tế khỏi danh sách (và file xuất). */
const LIST_COL_OFF = ['CONTRACT_NO', 'DOC_QTY', 'ACTUAL_QTY'];

function args() {
  const a = process.argv.slice(2);
  const opt = (n) => (a.includes(n) ? a[a.indexOf(n) + 1] : null);
  return { apply: a.includes('--apply'), output: opt('--output'), restore: opt('--restore') };
}

async function connect() {
  if (!process.env.DB_PASSWORD) throw new Error('Thiếu DB_PASSWORD');
  return oracledb.getConnection({
    user: process.env.DB_USER || 'dtnn_business',
    password: process.env.DB_PASSWORD,
    connectString: process.env.DB_DSN || '10.15.24.105:1521/orcl',
  });
}

const rows = async (conn, sql, binds = {}) =>
  (await conn.execute(sql, binds, { outFormat: oracledb.OUT_FORMAT_OBJECT })).rows;

const same = (a, b) => (a ?? null) === (b ?? null) || String(a ?? '') === String(b ?? '');

async function plan(conn) {
  const [type] = await rows(conn, 'SELECT DOC_TYPE_ID FROM DOC_TYPE WHERE DOC_TYPE_CODE=:c', { c: DOC_TYPE_CODE });
  if (!type) throw new Error('Không thấy DOC_TYPE ' + DOC_TYPE_CODE);
  const id = type.DOC_TYPE_ID;
  const fields = await rows(conn, 'SELECT * FROM DOC_TYPE_FIELD WHERE DOC_TYPE_ID=:id AND GRID_KEY IS NULL AND STATUS=1 FOR UPDATE', { id });
  const byKey = new Map(fields.map((f) => [f.FIELD_KEY, f]));
  const out = { docTypeId: id, fields: [], rules: [], ruleInserts: [], listCols: [], grid: null, keyInserts: [], fieldInserts: [] };

  const targets = { ...FIELD_CHANGES };
  for (const [key, wrap] of Object.entries(FIELD_WRAPS)) {
    const f = byKey.get(key);
    if (!f) throw new Error('Thiếu trường ' + key);
    if (!String(f.SOURCE_REF ?? '').includes(':SAMPLING_MINUTES_NO')) targets[key] = { ...targets[key], ...wrap(f.SOURCE_REF) };
  }
  for (const [key, set] of Object.entries(targets)) {
    const f = byKey.get(key);
    if (!f) throw new Error('Thiếu trường ' + key);
    const diff = Object.fromEntries(Object.entries(set).filter(([c, v]) => !same(f[c], v)));
    if (Object.keys(diff).length) out.fields.push({ id: f.DOC_TYPE_FIELD_ID, key, before: pick(f, Object.keys(diff)), set: diff });
  }

  const rules = await rows(
    conn,
    'SELECT r.*,f.FIELD_KEY,f.GRID_KEY FROM DOC_FIELD_RULE r JOIN DOC_TYPE_FIELD f ON f.DOC_TYPE_FIELD_ID=r.DOC_TYPE_FIELD_ID ' +
      'WHERE f.DOC_TYPE_ID=:id FOR UPDATE OF r.MSG_KEY',
    { id },
  );
  for (const r of rules) {
    const change = RULE_CHANGES.find((c) => Object.entries(c.match).every(([k, v]) => same(r[k], v)));
    if (!change) continue;
    const diff = Object.fromEntries(Object.entries(change.set).filter(([c, v]) => !same(r[c], v)));
    if (Object.keys(diff).length) out.rules.push({ id: r.DOC_FIELD_RULE_ID, key: r.FIELD_KEY, before: pick(r, Object.keys(diff)), set: diff });
  }
  for (const ins of RULE_INSERTS) {
    const exists = rules.some(
      (r) => r.STATUS === 1 && !r.GRID_KEY && r.FIELD_KEY === ins.FIELD_KEY && r.RULE_KIND === ins.RULE_KIND &&
        same(r.RULE_PARAM, ins.RULE_PARAM) && same(r.COMPARE_FIELD, ins.COMPARE_FIELD) && same(r.COMPARE_OP, ins.COMPARE_OP),
    );
    if (!exists) out.ruleInserts.push({ ...ins, DOC_TYPE_FIELD_ID: byKey.get(ins.FIELD_KEY).DOC_TYPE_FIELD_ID });
  }

  const cols = await rows(conn, 'SELECT * FROM DOC_TYPE_LIST_COL WHERE DOC_TYPE_ID=:id FOR UPDATE', { id });
  for (const c of cols.filter((x) => LIST_COL_OFF.includes(x.FIELD_KEY) && x.STATUS !== 0)) {
    out.listCols.push({ id: c.DOC_TYPE_LIST_COL_ID, key: c.FIELD_KEY, before: { STATUS: c.STATUS }, set: { STATUS: 0 } });
  }

  const [grid] = await rows(conn, "SELECT * FROM DOC_TYPE_GRID WHERE DOC_TYPE_ID=:id AND GRID_KEY='CRITERIA' FOR UPDATE", { id });
  if (grid && grid.SOURCE_REF !== CRITERIA_SQL) {
    out.grid = { id: grid.DOC_TYPE_GRID_ID, before: { SOURCE_REF: grid.SOURCE_REF }, set: { SOURCE_REF: CRITERIA_SQL } };
  }

  for (const k of FIELD_KEY_INSERTS) {
    const [n] = await rows(conn, 'SELECT COUNT(*) N FROM DOC_FIELD_KEY WHERE FIELD_KEY=:k', { k: k.FIELD_KEY });
    if (!n.N) out.keyInserts.push(k);
  }
  out.fieldInserts = FIELD_INSERTS.filter((f) => !byKey.has(f.FIELD_KEY));
  return out;
}

const pending = (p) =>
  p.fields.length + p.rules.length + p.ruleInserts.length + p.listCols.length + (p.grid ? 1 : 0) + p.keyInserts.length + p.fieldInserts.length;

async function insertFieldKey(conn, k) {
  const r = await conn.execute(
    'INSERT INTO DOC_FIELD_KEY (DOC_FIELD_KEY_ID,FIELD_KEY,LABEL_VI,DATA_TYPE,STORAGE,SHOW_IN_LIST,STATUS,CREATED_BY,CREATED_AT) ' +
      "VALUES (SEQ_DOC_FIELD_KEY.NEXTVAL,:k,:l,'STRING','ATTR',0,1,:usr,SYSTIMESTAMP) RETURNING DOC_FIELD_KEY_ID INTO :rid",
    { k: k.FIELD_KEY, l: k.LABEL_VI, usr: BY, rid: { dir: oracledb.BIND_OUT, type: oracledb.NUMBER } },
  );
  return r.outBinds.rid[0];
}

/** Ô ẩn tự điền theo Biên bản lấy mẫu (LABEL, SQL, DEPENDS_ON SAMPLING_MINUTES_NO) ở khối Thông tin chung. */
async function insertField(conn, docTypeId, f) {
  const r = await conn.execute(
    'INSERT INTO DOC_TYPE_FIELD (DOC_TYPE_FIELD_ID,DOC_TYPE_ID,FIELD_KEY,SECTION_CODE,SORT_ORDER,COL_SPAN,LABEL,WIDGET,SOURCE_KIND,' +
      'SOURCE_REF,DEPENDS_ON,CLEAR_ON_PARENT_CHANGE,VISIBLE_WHEN,READONLY_WHEN,STATUS,CLEAR_ON_CLONE,CREATED_BY,CREATED_AT) VALUES ' +
      "(SEQ_DOC_TYPE_FIELD.NEXTVAL,:d,:k,'S01_INFO',:s,1,:l,'LABEL','SQL',:src,'SAMPLING_MINUTES_NO',1,'FALSE','ALWAYS',1,0,:usr,SYSTIMESTAMP) " +
      'RETURNING DOC_TYPE_FIELD_ID INTO :rid',
    { d: docTypeId, k: f.FIELD_KEY, s: f.SORT_ORDER, l: f.LABEL, src: f.SOURCE_REF, usr: BY, rid: { dir: oracledb.BIND_OUT, type: oracledb.NUMBER } },
  );
  return r.outBinds.rid[0];
}

const pick = (o, keys) => Object.fromEntries(keys.map((k) => [k, o[k] ?? null]));

async function update(conn, table, idCol, id, set) {
  const cols = Object.keys(set);
  const sql = `UPDATE ${table} SET ${cols.map((c, i) => `${c}=:v${i}`).join(',')},UPDATED_BY=:usr,UPDATED_AT=SYSTIMESTAMP WHERE ${idCol}=:id`;
  const binds = Object.fromEntries(cols.map((c, i) => [`v${i}`, set[c]]));
  const r = await conn.execute(sql, { ...binds, usr: BY, id });
  if (r.rowsAffected !== 1) throw new Error(`${table} ${id}: cập nhật ${r.rowsAffected} dòng`);
}

/** Kiểm từng SQL nguồn mới parse được trước khi ghi (gồm SQL bọc lại và SQL của ô mới). */
async function parseSql(conn, p) {
  const planned = [...p.fields.map((f) => f.set.SOURCE_REF), ...p.fieldInserts.map((f) => f.SOURCE_REF)].filter(Boolean);
  for (const sql of [CRITERIA_SQL, STOCK_SQL, STORAGE_METHOD_SQL, SAMPLING_DATE_SQL, CONCLUSION_SQL, BASIS_SQL, ...planned]) {
    const names = [...new Set([...sql.replace(/'[^']*'/g, '').matchAll(/:([A-Za-z_]\w*)/g)].map((m) => m[1]))];
    await conn.execute(`SELECT COUNT(*) FROM (${sql})`, Object.fromEntries(names.map((n) => [n, null])));
  }
}

async function apply(conn, p) {
  for (const f of p.fields) await update(conn, 'DOC_TYPE_FIELD', 'DOC_TYPE_FIELD_ID', f.id, f.set);
  for (const r of p.rules) await update(conn, 'DOC_FIELD_RULE', 'DOC_FIELD_RULE_ID', r.id, r.set);
  for (const c of p.listCols) await update(conn, 'DOC_TYPE_LIST_COL', 'DOC_TYPE_LIST_COL_ID', c.id, c.set);
  if (p.grid) await update(conn, 'DOC_TYPE_GRID', 'DOC_TYPE_GRID_ID', p.grid.id, p.grid.set);
  p.insertedRuleIds = [];
  for (const ins of p.ruleInserts) {
    const r = await conn.execute(
      'INSERT INTO DOC_FIELD_RULE (DOC_FIELD_RULE_ID,DOC_TYPE_FIELD_ID,RULE_KIND,RULE_PARAM,COMPARE_FIELD,COMPARE_OP,MSG_KEY,SEVERITY,' +
        "SORT_ORDER,STATUS,CREATED_BY,CREATED_AT) VALUES (SEQ_DOC_FIELD_RULE.NEXTVAL,:f,:k,:p,:cf,:co,:m,'ERROR',:s,1,:usr,SYSTIMESTAMP) " +
        'RETURNING DOC_FIELD_RULE_ID INTO :rid',
      {
        f: ins.DOC_TYPE_FIELD_ID, k: ins.RULE_KIND, p: ins.RULE_PARAM ?? null, cf: ins.COMPARE_FIELD ?? null,
        co: ins.COMPARE_OP ?? null, m: ins.MSG_KEY, s: ins.SORT_ORDER, usr: BY,
        rid: { dir: oracledb.BIND_OUT, type: oracledb.NUMBER },
      },
    );
    p.insertedRuleIds.push(r.outBinds.rid[0]);
  }
  p.insertedKeyIds = [];
  for (const k of p.keyInserts) p.insertedKeyIds.push(await insertFieldKey(conn, k));
  p.insertedFieldIds = [];
  for (const f of p.fieldInserts) p.insertedFieldIds.push(await insertField(conn, p.docTypeId, f));
  const again = await plan(conn);
  const left = pending(again);
  if (left) throw new Error('Đọc lại vẫn còn ' + left + ' thay đổi: ' + JSON.stringify(again));
}

async function restore(conn, file) {
  const b = JSON.parse(fs.readFileSync(file, 'utf8'));
  for (const f of b.fields) await update(conn, 'DOC_TYPE_FIELD', 'DOC_TYPE_FIELD_ID', f.id, f.before);
  for (const r of b.rules) await update(conn, 'DOC_FIELD_RULE', 'DOC_FIELD_RULE_ID', r.id, r.before);
  for (const c of b.listCols) await update(conn, 'DOC_TYPE_LIST_COL', 'DOC_TYPE_LIST_COL_ID', c.id, c.before);
  if (b.grid) await update(conn, 'DOC_TYPE_GRID', 'DOC_TYPE_GRID_ID', b.grid.id, b.grid.before);
  for (const rid of b.insertedRuleIds ?? []) {
    const r = await conn.execute('DELETE FROM DOC_FIELD_RULE WHERE DOC_FIELD_RULE_ID=:rid AND CREATED_BY=:usr', { rid, usr: BY });
    if (r.rowsAffected !== 1) throw new Error('Không xoá được luật ' + rid);
  }
  for (const [table, idCol, ids] of [
    ['DOC_TYPE_FIELD', 'DOC_TYPE_FIELD_ID', b.insertedFieldIds],
    ['DOC_FIELD_KEY', 'DOC_FIELD_KEY_ID', b.insertedKeyIds],
  ]) {
    for (const rid of ids ?? []) {
      const r = await conn.execute(`DELETE FROM ${table} WHERE ${idCol}=:rid AND CREATED_BY=:usr`, { rid, usr: BY });
      if (r.rowsAffected !== 1) throw new Error(`Không xoá được ${table} ${rid}`);
    }
  }
}

(async () => {
  const a = args();
  const conn = await connect();
  try {
    if (a.restore) {
      await restore(conn, a.restore);
      await conn.commit();
      console.log('Đã khôi phục theo', a.restore);
      return;
    }
    const p = await plan(conn);
    await parseSql(conn, p);
    console.log(
      `Trường: ${p.fields.length} · Luật sửa: ${p.rules.length} · Luật thêm: ${p.ruleInserts.length} · Cột DS: ${p.listCols.length} · ` +
        `Lưới: ${p.grid ? 1 : 0} · Khoá trường thêm: ${p.keyInserts.length} · Ô thêm: ${p.fieldInserts.length}`,
    );
    if (a.apply) {
      await apply(conn, p);
      if (a.output) fs.writeFileSync(a.output, JSON.stringify(p, null, 1));
      await conn.commit();
      console.log('Đã ghi. Backup:', a.output);
    } else {
      if (a.output) fs.writeFileSync(a.output, JSON.stringify(p, null, 1));
      await conn.rollback();
      console.log('Chỉ lập kế hoạch:', a.output);
    }
  } catch (e) {
    await conn.rollback();
    throw e;
  } finally {
    await conn.close();
  }
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
