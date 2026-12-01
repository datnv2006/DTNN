import type {
  OpeningBalanceGoods,
  OpeningBalanceLine,
  OpeningBalanceLocation,
  OpeningBalanceOptions,
  OpeningBalancePath,
  OpeningBalanceRow,
  SelectOption,
} from './opening-balance.dto';

export type LocationIndex = ReadonlyMap<number, OpeningBalanceLocation>;

export const indexLocations = (locations: OpeningBalanceLocation[]): LocationIndex =>
  new Map(locations.map((l) => [l.id, l]));

/** Nút và các nút cha (từ dưới lên). */
const selfAndAncestors = (index: LocationIndex, id: number | null | undefined): OpeningBalanceLocation[] => {
  const chain: OpeningBalanceLocation[] = [];
  let node = id == null ? undefined : index.get(id);
  let guard = 0;
  while (node && guard++ < 50) {
    chain.push(node);
    node = node.parentId == null ? undefined : index.get(node.parentId);
  }
  return chain;
};

/** Ngăn/Lô → Điểm kho · Nhà kho (gần nhất) · Ngăn · Lô. */
export const pathOf = (index: LocationIndex, warehouseId: number | null | undefined): OpeningBalancePath => {
  const chain = selfAndAncestors(index, warehouseId);
  const first = (level: string) => chain.find((n) => n.level === level)?.id ?? null;
  return {
    siteId: first('SITE'),
    buildingId: first('BUILDING'),
    compartmentId: first('COMPARTMENT'),
    lotId: first('LOT'),
  };
};

const nameOf = (index: LocationIndex, id: number | null): string => (id == null ? '' : (index.get(id)?.name ?? ''));

export const sites = (locations: OpeningBalanceLocation[]): SelectOption[] =>
  locations.filter((l) => l.level === 'SITE').map((l) => ({ value: l.id, label: l.name }));

/** Nhà kho dưới Điểm kho — Nhà kho lồng nhiều cấp: gộp cả kho con, thụt lề theo cấp (như prototype). */
export const buildingsUnder = (locations: OpeningBalanceLocation[], siteId: number | null): SelectOption[] => {
  if (siteId == null) {
    return [];
  }
  const out: SelectOption[] = [];
  const walk = (parentId: number, depth: number) => {
    for (const b of locations.filter((l) => l.level === 'BUILDING' && l.parentId === parentId)) {
      out.push({ value: b.id, label: `${'— '.repeat(depth)}${b.name}` });
      walk(b.id, depth + 1);
    }
  };
  walk(siteId, 0);
  return out;
};

export const childrenOf = (
  locations: OpeningBalanceLocation[],
  parentId: number | null,
  level: 'COMPARTMENT' | 'LOT',
): SelectOption[] =>
  parentId == null
    ? []
    : locations
        .filter((l) => l.level === level && l.parentId === parentId)
        .map((l) => ({ value: l.id, label: l.name }));

export const goodsLabel = (g: OpeningBalanceGoods | undefined): string => (g ? `${g.code} - ${g.name}` : '');

export const toRow = (
  line: OpeningBalanceLine,
  key: number,
  index: LocationIndex,
  goods: ReadonlyMap<number, OpeningBalanceGoods>,
): OpeningBalanceRow => {
  const p = pathOf(index, line.warehouseId);
  const g = line.goodsId == null ? undefined : goods.get(line.goodsId);
  return {
    ...line,
    key,
    siteName: nameOf(index, p.siteId),
    buildingName: nameOf(index, p.buildingId),
    compartmentName: nameOf(index, p.compartmentId),
    lotName: nameOf(index, p.lotId),
    goodsLabel: goodsLabel(g),
    uomLabel: g?.uomName || g?.uom || '',
  };
};

export const toRows = (
  lines: OpeningBalanceLine[],
  options: OpeningBalanceOptions,
  startKey = 1,
): OpeningBalanceRow[] => {
  const index = indexLocations(options.locations);
  const goods = new Map(options.goods.map((g) => [g.id, g]));
  return lines.map((line, i) => toRow(line, startKey + i, index, goods));
};

/** Bỏ trường hiển thị trước khi gửi BE. */
export const toLine = (row: OpeningBalanceRow): OpeningBalanceLine => ({
  id: row.id ?? null,
  warehouseId: row.warehouseId,
  goodsId: row.goodsId,
  unitPrice: row.unitPrice,
  qty: row.qty,
  usedArea: row.usedArea ?? null,
});

/** Thông điệp lỗi BE (BE nối nhiều lỗi bằng xuống dòng — mỗi lỗi một dòng). */
export const errorLines = (error: unknown): string[] => {
  const raw = error as { response?: unknown } | null;
  const response = (raw && typeof raw === 'object' && 'response' in raw ? raw.response : raw) as {
    error?: { detail?: string; message?: string };
  } | null;
  const text = response?.error?.message || response?.error?.detail || '';
  return text
    .split('\n')
    .map((s) => s.trim())
    .filter((s) => s.length > 0);
};
