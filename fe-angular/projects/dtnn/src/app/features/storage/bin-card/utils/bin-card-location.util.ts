import { BIN_CARD_WH_LEVEL } from './warehouse-tree.util';

/** Cấp tối thiểu để lưu thẻ kho: Ngăn hoặc Lô (the-kho.md). */
export function isBinCardLocationLevel(level?: string | null): boolean {
  return level === BIN_CARD_WH_LEVEL.COMPARTMENT || level === BIN_CARD_WH_LEVEL.LOT;
}
