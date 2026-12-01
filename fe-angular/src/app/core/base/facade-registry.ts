export abstract class FacadeRegistry {
  protected abstract init(): void;
  protected abstract destroy(): void;
  readonly ObjectAssign = Object.assign;
  readonly ObjectKeys = Object.keys;
  readonly ObjectValues = Object.values;
}
