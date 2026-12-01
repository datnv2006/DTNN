// [VENDORED tu base code doi tac] src/app/core/base/facade-registry.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/base/facade-registry.ts
export abstract class FacadeRegistry {
  protected abstract init(): void;
  protected abstract destroy(): void;
  readonly ObjectAssign = Object.assign;
  readonly ObjectKeys = Object.keys;
  readonly ObjectValues = Object.values;
}
