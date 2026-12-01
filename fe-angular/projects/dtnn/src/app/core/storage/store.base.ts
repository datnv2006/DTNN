// [VENDORED tu base code doi tac] src/app/core/storage/store.base.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/storage/store.base.ts
export interface StoreBase<T> {
  storeType: T;
  setup(): void;
  hasKey(key: string): boolean;
  get(key: string): unknown;
  remove(key: string): void;
  set(key: string, value: unknown): void;
  clearAll(): void;
}
