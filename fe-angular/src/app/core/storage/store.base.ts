export interface StoreBase<T> {
  storeType: T;
  setup(): void;
  hasKey(key: string): boolean;
  get(key: string): unknown;
  remove(key: string): void;
  set(key: string, value: unknown): void;
  clearAll(): void;
}
