import { formatDate } from '@utils/format-date';
import { stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import { QUALITY_STATUS } from '../../shared/constants/quality-common.const';
import type { QualityOption } from '../../shared/dto/quality-common.dto';
import { DOC_REGISTER_EMPTY, DOC_REGISTER_SAVED_TEXT_ID } from '../constants/doc-register.const';
import type {
  DocRegisterOption,
  DocRegisterRecord,
  DocRegisterTreeCategory,
  DocRegisterTreeSelection,
} from '../dto/doc-register.dto';

/** Nút "Tất cả chứng thư" — bỏ lọc theo cây. */
export const DOC_REGISTER_TREE_ALL: DocRegisterTreeSelection = { categoryId: null, goodsId: null };

export const isSameTreeSelection = (a: DocRegisterTreeSelection, b: DocRegisterTreeSelection): boolean =>
  a.categoryId === b.categoryId && a.goodsId === b.goodsId;

/** Chỉ bản ghi Hiệu lực mới Sửa/Xóa được; Hết hiệu lực chỉ còn Xem (md dòng 59). Backend chặn cùng điều kiện. */
export const isDocRegisterEditable = (row: Pick<DocRegisterRecord, 'status'> | null | undefined): boolean =>
  row?.status === QUALITY_STATUS.ACTIVE;

/**
 * Khoảng ngày của một cột gộp: `dd/mm/yyyy - dd/mm/yyyy`; chỉ có một ngày thì hiện ngày đó; không có ngày nào thì `—`
 * (md dòng 49-50). Ngày không đọc được coi như không có.
 */
export const formatDateRange = (from?: string | null, to?: string | null): string => {
  const start = formatDate(from, false);
  const end = formatDate(to, false);
  if (start && end) {
    return `${start} - ${end}`;
  }
  return start || end || DOC_REGISTER_EMPTY;
};

/** Nhãn hiển thị của một lựa chọn: `label` → `name` → `code` (backend: "rỗng thì FE dùng name"). */
export const docRegisterOptionLabel = (option: DocRegisterOption): string =>
  (option.label ?? '').trim() || (option.name ?? '').trim() || (option.code ?? '').trim();

/**
 * Nguồn combobox → `{ value, label }`. Bỏ lựa chọn không có khóa (vd Loại hàng thiếu id) thay vì để dòng chọn
 * được mà không lưu được.
 */
export const mapDocRegisterOptions = <T extends string | number>(
  items: readonly DocRegisterOption[] | null | undefined,
  pickValue: (item: DocRegisterOption) => T | null | undefined,
): QualityOption<T>[] => {
  const options: QualityOption<T>[] = [];
  for (const item of items ?? []) {
    const value = pickValue(item);
    if (value != null) {
      options.push({ value, label: docRegisterOptionLabel(item) || String(value) });
    }
  }
  return options;
};

/** Gói thầu (chuỗi thuần): bỏ ô trống, bỏ trùng, giữ thứ tự backend đã xếp. */
export const mapDocRegisterTextOptions = (values: readonly string[] | null | undefined): QualityOption<string>[] => {
  const seen = new Set<string>();
  const options: QualityOption<string>[] = [];
  for (const raw of values ?? []) {
    const value = (raw ?? '').trim();
    if (value && !seen.has(value)) {
      seen.add(value);
      options.push({ value, label: value });
    }
  }
  return options;
};

/**
 * Bản ghi cũ có thể trỏ tới giá trị mà danh mục hiện không còn liệt kê (hợp đồng bị rút, loại chứng từ / tổ chức đã
 * Hết hiệu lực, kho ngoài chi cục…). Thêm đúng giá trị đã lưu vào đầu danh sách để ô không hiện trống — backend vẫn
 * cho lưu lại khi người dùng không đổi ô đó. Đã có trong danh sách hoặc bản ghi không có giá trị thì giữ nguyên.
 */
export const withSavedOption = <T extends string | number>(
  options: QualityOption<T>[],
  value: T | null | undefined,
  label: string | null | undefined,
): QualityOption<T>[] => {
  if (value == null || options.some((option) => option.value === value)) {
    return options;
  }
  return [{ value, label: (label ?? '').trim() || String(value) }, ...options];
};

/**
 * Ô danh mục mà bản ghi chỉ có CHỮ (khóa trống — nhập từ file không khớp danh mục): thêm một lựa chọn mang giá trị giả
 * `sentinel` với nhãn là chữ đã lưu, để Xem/Sửa hiện đúng giá trị đã lưu (md dòng 135). Có khóa hoặc không có chữ thì giữ nguyên.
 */
export const withSavedTextOption = <T extends string | number>(
  options: QualityOption<T>[],
  key: T | null | undefined,
  text: string | null | undefined,
  sentinel: T,
): QualityOption<T>[] => {
  const label = (text ?? '').trim();
  return key != null || !label ? options : [{ value: sentinel, label }, ...options];
};

/** Tên hàng kèm Loại hàng cha — để ô Tên hàng hóa cascade theo Loại hàng đã chọn. */
export interface DocRegisterGoodsOption extends QualityOption<number> {
  parentId: number | null;
}

/** Nguồn Tên hàng → `{ value: id, label, parentId }`; bỏ dòng thiếu id. */
export const mapDocRegisterGoodsOptions = (
  items: readonly DocRegisterOption[] | null | undefined,
): DocRegisterGoodsOption[] => {
  const options: DocRegisterGoodsOption[] = [];
  for (const item of items ?? []) {
    if (item.id != null) {
      options.push({
        value: item.id,
        label: docRegisterOptionLabel(item) || String(item.id),
        parentId: item.parentId ?? null,
      });
    }
  }
  return options;
};

/**
 * Bản ghi cũ trỏ tới Tên hàng không còn trong danh mục: thêm đúng Tên hàng đã lưu (kèm Loại hàng của bản ghi). Tên hàng
 * chỉ có CHỮ (nhập từ file) thì thêm lựa chọn giá trị giả, treo dưới Loại hàng của bản ghi (hoặc dưới Loại hàng giả khi
 * Loại hàng cũng chỉ có chữ).
 */
export const withSavedGoodsOption = (
  goods: DocRegisterGoodsOption[],
  record: Pick<DocRegisterRecord, 'goodsId' | 'goodsName' | 'goodsCategoryId'> | null | undefined,
): DocRegisterGoodsOption[] => {
  const goodsId = record?.goodsId;
  const savedText = (record?.goodsName ?? '').trim();
  if (goodsId == null && savedText) {
    const parentId = record?.goodsCategoryId ?? DOC_REGISTER_SAVED_TEXT_ID;
    return [{ value: DOC_REGISTER_SAVED_TEXT_ID, label: savedText, parentId }, ...goods];
  }
  if (goodsId == null || goods.some((item) => item.value === goodsId)) {
    return goods;
  }
  return [
    {
      value: goodsId,
      label: (record?.goodsName ?? '').trim() || String(goodsId),
      parentId: record?.goodsCategoryId ?? null,
    },
    ...goods,
  ];
};

/** Tên hàng thuộc một Loại hàng; chưa chọn Loại hàng thì rỗng (ô Tên hàng hóa bị khóa — md dòng 83). */
export const goodsOfCategory = (
  goods: readonly DocRegisterGoodsOption[],
  categoryId: number | null | undefined,
): QualityOption<number>[] =>
  categoryId == null
    ? []
    : goods.filter((item) => item.parentId === categoryId).map(({ value, label }) => ({ value, label }));

/**
 * Số hợp đồng → Ngày ký (`yyyy-MM-dd`) — nguồn tự điền ô Ngày ký hợp đồng. Hợp đồng của bản ghi đã lưu mà danh sách không
 * còn thì lấy ngày ký đã lưu theo bản ghi.
 */
export const buildContractDateMap = (
  contracts: readonly DocRegisterOption[] | null | undefined,
  record: Pick<DocRegisterRecord, 'contractNo' | 'contractSignDate'> | null | undefined,
): Map<string, string | null> => {
  const dates = new Map<string, string | null>();
  for (const contract of contracts ?? []) {
    if (contract.code) {
      dates.set(contract.code, contract.date ?? null);
    }
  }
  if (record?.contractNo && !dates.has(record.contractNo)) {
    dates.set(record.contractNo, record.contractSignDate ?? null);
  }
  return dates;
};

/**
 * Lọc cây Loại hàng / Tên hàng phía FE (md dòng 34): gần đúng, không phân biệt dấu/hoa thường, chỉ theo TÊN.
 * Loại khớp → giữ đủ Tên hàng con; chỉ Tên hàng khớp → giữ đúng các Tên hàng khớp; không khớp gì → bỏ loại đó.
 * Từ khóa trống trả nguyên cây.
 */
export const filterDocRegisterTree = (
  categories: readonly DocRegisterTreeCategory[],
  keyword: string | null | undefined,
): DocRegisterTreeCategory[] => {
  const needle = stripVietnameseAccents(keyword);
  if (!needle) {
    return [...categories];
  }
  const result: DocRegisterTreeCategory[] = [];
  for (const category of categories) {
    const categoryHit = stripVietnameseAccents(category.name).includes(needle);
    const goods = categoryHit
      ? category.goods
      : category.goods.filter((item) => stripVietnameseAccents(item.name).includes(needle));
    if (categoryHit || goods.length > 0) {
      result.push(goods === category.goods ? category : { ...category, goods });
    }
  }
  return result;
};

/** Các Loại hàng còn Tên hàng hiển thị sau khi lọc — nhánh cần mở khi đang tìm. */
export const categoriesWithGoods = (categories: readonly DocRegisterTreeCategory[]): Set<number> =>
  new Set(categories.filter((category) => category.goods.length > 0).map((category) => category.id));
